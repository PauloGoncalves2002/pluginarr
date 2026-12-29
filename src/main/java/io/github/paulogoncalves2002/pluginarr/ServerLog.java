package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The errors in the server's own log since it started. The file is used because it also holds what went wrong
 * before this plugin was loaded.
 */
class ServerLog {
    private static final Pattern HEAD = Pattern.compile("\\[(\\d\\d:\\d\\d:\\d\\d)] \\[.*?/([A-Z]+)]: (.*)");
    private static final Pattern FRAME = Pattern.compile("\\s*at [^\\s(]+\\(.*");
    /** Plugins that print an error themselves give each line of it its own heading. */
    private static final Pattern CONTINUES = Pattern.compile(
            "(?:\\[[^]]+] ){0,2}(\\s*at [^\\s(]+\\(.*|Caused by: .*|\\s*Suppressed: .*|\\s*\\.\\.\\. \\d+ (?:more|common).*)");
    private static final Pattern FRAME_JAR = Pattern.compile("~?\\[([^\\[\\]:]+\\.jar):");
    private static final int MOST_PROBLEMS = 300;
    private static final int MOST_LINES = 40;
    private static final int MOST_TEXT = 1000;
    private static final int PIECE = 1 << 20;

    /** The same error, however often it happened. */
    static final class Problem {
        private final String level;
        private final String message;
        private final List<String> lines = new ArrayList<>();
        private final Instant first;
        private Instant last;
        private int count = 1;
        private boolean kept;

        private Problem(String level, String message, Instant time) {
            this.level = level;
            this.message = message;
            this.first = time;
            this.last = time;
        }

        JsonObject json() {
            return Json.object("level", level, "message", message, "detail", lines.isEmpty() ? null
                    : String.join("\n", lines), "count", count, "first", first, "last", last);
        }

        /** The plugin the error belongs to, or null when the log does not tell. */
        String owner(Collection<InstalledPlugin> plugins) {
            for (InstalledPlugin plugin : plugins) {
                if (message.startsWith("[" + plugin.name() + "]")) {
                    return plugin.name();
                }
            }
            for (InstalledPlugin plugin : plugins) {
                if (mentions(plugin.name() + " v") || mentions(plugin.file().getFileName().toString())) {
                    return plugin.name();
                }
            }
            for (String line : lines) {
                Matcher jar = FRAME_JAR.matcher(line);
                if (jar.find()) {
                    for (InstalledPlugin plugin : plugins) {
                        if (plugin.file().getFileName().toString().equals(jar.group(1))) {
                            return plugin.name();
                        }
                    }
                }
            }
            return null;
        }

        /** "Core v" is not a mention of Core in "Multiverse-Core v5". */
        private boolean mentions(String text) {
            for (int at = message.indexOf(text); at >= 0; at = message.indexOf(text, at + 1)) {
                char before = at == 0 ? ' ' : message.charAt(at - 1);
                if (!Character.isLetterOrDigit(before) && before != '-' && before != '_') {
                    return true;
                }
            }
            return false;
        }
    }

    private final Path file;
    private final Clock clock;
    private final Map<String, Problem> problems = new LinkedHashMap<>();
    private long position;
    private boolean understood;
    /** The error whose lines are being read. */
    private Problem current;

    ServerLog(Path file, Clock clock) {
        this.file = file;
        this.clock = clock;
    }

    /** False when there is no log, or its format is not the usual one. */
    synchronized boolean readable() {
        return understood;
    }

    /** Reads what was added since the last time. */
    synchronized List<Problem> read() {
        try {
            if (Files.exists(file)) {
                readNew();
            }
        } catch (IOException unavailable) {
            // What was read before still holds, and the next call tries again.
        }
        keep(current);
        return List.copyOf(problems.values());
    }

    private void readNew() throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
            if (in.length() < position) {
                // The server starts a new file at midnight.
                position = 0;
            }
            byte[] buffer = new byte[PIECE];
            while (position < in.length()) {
                in.seek(position);
                int read = in.read(buffer);
                int end = read;
                while (end > 0 && buffer[end - 1] != '\n') {
                    end--;
                }
                if (end == 0) {
                    if (read < buffer.length) {
                        return;
                    }
                    end = read;
                }
                new String(buffer, 0, end, StandardCharsets.UTF_8).lines().forEach(this::line);
                position += end;
            }
        }
    }

    private void line(String line) {
        Matcher head = HEAD.matcher(line);
        if (!head.matches()) {
            detail(line);
            return;
        }
        understood = true;
        Matcher continues = CONTINUES.matcher(head.group(3));
        if (current != null && continues.matches()) {
            detail(continues.group(1));
            return;
        }
        if (current != null && current.level.equals("ERROR")) {
            keep(current);
        }
        current = null;
        String level = head.group(2).equals("FATAL") ? "ERROR" : head.group(2);
        if (level.equals("ERROR") || level.equals("WARN")) {
            current = new Problem(level, cut(head.group(3)), time(head.group(1)));
        }
    }

    private void detail(String line) {
        if (current == null || line.isBlank()) {
            return;
        }
        if (current.lines.size() < MOST_LINES) {
            current.lines.add(cut(line));
        }
        if (FRAME.matcher(line).matches()) {
            keep(current);
        }
    }

    /** A warning counts only when it comes with a stack trace: the others are mostly advice. */
    private void keep(Problem problem) {
        if (problem == null || problem.kept
                || problem.level.equals("WARN") && problem.lines.stream().noneMatch(l -> FRAME.matcher(l).matches())) {
            return;
        }
        String where = problem.lines.stream().filter(l -> FRAME.matcher(l).matches()).findFirst().orElse("");
        String key = problem.message.replaceAll("\\d+", "0") + "\n" + where;
        Problem same = problems.get(key);
        problem.kept = true;
        if (same != null) {
            same.count++;
            same.last = problem.last;
        } else if (problems.size() < MOST_PROBLEMS) {
            problems.put(key, problem);
        }
    }

    private static String cut(String text) {
        return text.length() > MOST_TEXT ? text.substring(0, MOST_TEXT) + "…" : text;
    }

    /** The log gives no date, so this takes the last time the clock showed it. */
    private Instant time(String text) {
        ZonedDateTime now = ZonedDateTime.now(clock);
        LocalDate day = now.toLocalDate();
        ZonedDateTime time = day.atTime(LocalTime.parse(text)).atZone(now.getZone());
        return (time.isAfter(now.plusMinutes(1)) ? time.minusDays(1) : time).toInstant();
    }
}
