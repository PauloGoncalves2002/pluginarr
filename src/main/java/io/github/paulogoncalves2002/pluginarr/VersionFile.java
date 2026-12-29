package io.github.paulogoncalves2002.pluginarr;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * The server version chosen in Pluginarr. The itzg/minecraft-server image installs the server each time it
 * starts, and reads this file first when its LOAD_ENV_FROM_FILE setting names it.
 */
class VersionFile {
    /** Only a file with this name is written, so that settings someone keeps in another file are safe. */
    static final String NAME = "pluginarr-server.env";
    static final String LATEST = "LATEST";
    private static final String NOTE = "# Written by Pluginarr. The container does not start without this file.\n";

    /**
     * What the next start installs.
     *
     * @param minecraft a version, or LATEST
     * @param build     null for the newest one
     */
    record Choice(String minecraft, Integer build) {
        Choice {
            // The image runs the file as a script, so nothing else may ever get into it.
            if (!minecraft.matches("LATEST|\\d+(\\.\\d+){1,2}") || build != null && build < 1) {
                throw new IllegalArgumentException("Not a server version: " + minecraft + " " + build);
            }
        }
    }

    private final Path file;
    private final Choice otherwise;

    /** @param otherwise what the container's own settings say, for as long as nothing was chosen here */
    VersionFile(Path file, Choice otherwise) {
        this.file = file;
        this.otherwise = otherwise;
    }

    /** Null when the server does not run in that image, or the image is not set up to read the file. */
    static VersionFile of(Map<String, String> environment, String declared) {
        String path = environment.getOrDefault("LOAD_ENV_FROM_FILE", "");
        String type = environment.getOrDefault("DECLARED_TYPE", environment.getOrDefault("TYPE", ""));
        boolean fixedJar = !environment.getOrDefault("PAPER_CUSTOM_JAR", "").isBlank()
                || !environment.getOrDefault("PAPER_DOWNLOAD_URL", "").isBlank();
        if (declared == null || !path.startsWith("/") || !Path.of(path).endsWith(NAME) || !type.equalsIgnoreCase("PAPER")
                || fixedJar) {
            return null;
        }
        String build = environment.getOrDefault("PAPER_BUILD", "");
        try {
            return new VersionFile(Path.of(path), new Choice(declared.toUpperCase(java.util.Locale.ROOT),
                    build.matches("\\d{1,6}") ? Integer.valueOf(build) : null));
        } catch (IllegalArgumentException unusual) {
            return new VersionFile(Path.of(path), new Choice(LATEST, null));
        }
    }

    synchronized Choice read() throws IOException {
        if (!Files.exists(file)) {
            return otherwise;
        }
        Map<String, String> values = new HashMap<>();
        for (String line : Files.readAllLines(file)) {
            int equals = line.indexOf('=');
            if (equals > 0 && !line.startsWith("#")) {
                values.put(line.substring(0, equals).trim(), line.substring(equals + 1).trim());
            }
        }
        String build = values.getOrDefault("PAPER_BUILD", "");
        try {
            return values.containsKey("VERSION") ? new Choice(values.get("VERSION"),
                    build.isEmpty() ? null : Integer.valueOf(build)) : otherwise;
        } catch (IllegalArgumentException edited) {
            throw new IOException(file + " holds something else: " + edited.getMessage(), edited);
        }
    }

    synchronized void write(Choice choice) throws IOException {
        // PAPERBUILD is the older name of the same setting, and would win over an empty PAPER_BUILD.
        Settings.write(file, NOTE + "VERSION=" + choice.minecraft() + "\nPAPER_BUILD="
                + (choice.build() == null ? "" : choice.build()) + "\nPAPERBUILD=\n");
    }

    /** Puts the file back when someone removed it, because the container would not start again. */
    synchronized void ensure() throws IOException {
        if (!Files.exists(file)) {
            Settings.write(file, NOTE);
        }
    }
}
