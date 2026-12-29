package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/** Everything the plugin can do. The commands, the web page and the MCP server all go through here. */
class Manager {
    /** A problem to show to whoever asked, such as an unknown plugin name. */
    static class Refused extends Exception {
        Refused(String message) {
            super(message);
        }
    }

    /**
     * The server it runs on.
     *
     * @param imageVersion the VERSION setting of the itzg/minecraft-server Docker image, or null elsewhere
     */
    record Server(String software, String minecraft, int build, int java, String imageVersion) {
    }

    /** What the running server offers. */
    interface Runtime {
        /** "running", "disabled" or "not_loaded". */
        String state(String plugin);

        Instant started();

        void restart();

        /** What config.yml says; the web page can change it. */
        boolean restartAllowed();
    }

    private static final int MOST_CHANGES = 15;
    private static final int MOST_NOTES = 8000;

    private final Path plugins;
    private final Server server;
    private final Scanner scanner;
    private final Sites sites;
    private final Paper paper;
    private final Installer installer;
    private final Settings settings;
    private final boolean prereleases;
    private final Logger log;
    private final ServerLog serverLog;
    private final Runtime runtime;
    private final Map<String, JsonObject> changes = new ConcurrentHashMap<>();

    private final Object scanning = new Object();
    private final Map<String, Paper.Build> builds = new ConcurrentHashMap<>();
    private volatile List<Finding> findings = List.of();
    private volatile List<String> newerVersions = List.of();
    private volatile String paperError;
    private volatile Instant checked;
    private volatile boolean busy;
    private volatile int looked;
    private volatile int toLook;
    private volatile String checkError;
    private volatile boolean restarting;

    Manager(Path plugins, Server server, Scanner scanner, Sites sites, Paper paper, Installer installer,
            Settings settings, boolean prereleases, Runtime runtime, ServerLog serverLog, Logger log) {
        this.plugins = plugins;
        this.server = server;
        this.scanner = scanner;
        this.sites = sites;
        this.paper = paper;
        this.installer = installer;
        this.settings = settings;
        this.prereleases = prereleases;
        this.runtime = runtime;
        this.serverLog = serverLog;
        this.log = log;
    }

    /** Asks every site again, then downloads what is set to update by itself. */
    void check() throws IOException {
        synchronized (scanning) {
            busy = true;
            try {
                looked = 0;
                List<InstalledPlugin> found = InstalledPlugin.scan(plugins);
                toLook = found.size();
                findings = scanner.scan(found, settings.sources(), done -> looked = done);
                changes.clear();
                checkPaper();
                checked = Instant.now();
                updateAutomatically();
                checkError = null;
            } catch (IOException | RuntimeException failed) {
                checkError = String.valueOf(failed.getMessage());
                throw failed;
            } finally {
                busy = false;
            }
        }
    }

    /** Checks without making the caller wait, unless a check is running already. */
    void checkSoon() {
        if (busy) {
            return;
        }
        busy = true;
        looked = 0;
        toLook = 0;
        Thread.ofVirtual().name("Pluginarr check").start(() -> {
            try {
                check();
            } catch (IOException | RuntimeException failed) {
                log.warning("The update check failed: " + failed.getMessage());
            }
        });
    }

    private void checkPaper() {
        try {
            List<String> newer = paper.after(server.minecraft());
            List<String> all = new ArrayList<>(newer);
            all.add(server.minecraft());
            for (String version : all) {
                Paper.Build build = paper.latest(version);
                if (build != null) {
                    builds.put(version, build);
                }
            }
            newerVersions = newer.stream().filter(builds::containsKey).toList();
            paperError = null;
        } catch (IOException | RuntimeException failed) {
            paperError = failed.getMessage();
        }
    }

    private void updateAutomatically() throws IOException {
        Map<String, InstalledPlugin> staged = installer.staged();
        for (Finding finding : findings) {
            Release update = finding.update(server.minecraft(), false);
            String name = finding.plugin().name();
            if (settings.policy(name) != Settings.Policy.AUTO || !finding.automatic(update, server.minecraft())
                    || staged.containsKey(name)) {
                continue;
            }
            try {
                installer.stage(finding.plugin(), update, installed());
                log.info(name + " " + update.version() + " is downloaded and starts with the next restart.");
            } catch (IOException failed) {
                log.warning(name + " " + update.version() + " was not downloaded: " + failed.getMessage());
            }
        }
    }

    private List<InstalledPlugin> installed() {
        return findings.stream().map(Finding::plugin).toList();
    }

    private Finding find(String name) throws Refused {
        return findings.stream().filter(finding -> finding.plugin().name().equalsIgnoreCase(name)).findFirst()
                .orElseThrow(() -> new Refused(checked == null
                        ? "The first check has not finished yet." : "No plugin is called " + name + "."));
    }

    /** Downloads updates for the named plugins, or for all that have one. Returns one result per plugin. */
    JsonArray update(Collection<String> names) throws IOException, Refused {
        synchronized (scanning) {
            List<Finding> wanted = new ArrayList<>();
            if (names == null) {
                Map<String, InstalledPlugin> staged = installer.staged();
                findings.stream().filter(finding -> settings.policy(finding.plugin().name()) != Settings.Policy.IGNORE
                        && !staged.containsKey(finding.plugin().name())
                        && finding.installable(finding.update(server.minecraft(), prereleases))).forEach(wanted::add);
            } else {
                for (String name : names) {
                    wanted.add(find(name));
                }
            }
            JsonArray results = new JsonArray();
            for (Finding finding : wanted) {
                Release update = finding.update(server.minecraft(), prereleases);
                String problem = null;
                if (update == null) {
                    problem = "There is no update for it.";
                } else if (!finding.confirmed()) {
                    problem = "Its page was only guessed from the name. Confirm the page first.";
                } else if (!finding.installable(update)) {
                    problem = "It has to be downloaded by hand: " + update.page();
                } else {
                    try {
                        installer.stage(finding.plugin(), update, installed());
                        log.info(finding.plugin().name() + " " + update.version() + " was downloaded on request.");
                    } catch (IOException failed) {
                        problem = failed.getMessage();
                    }
                }
                results.add(Json.object("name", finding.plugin().name(), "version",
                        update == null ? null : update.version(), "downloaded", problem == null, "problem", problem));
            }
            return results;
        }
    }

    void cancel(String name) throws IOException, Refused {
        synchronized (scanning) {
            if (!installer.cancel(find(name).plugin().name())) {
                throw new Refused("Nothing is waiting for " + name + ".");
            }
        }
    }

    /** Goes back to a kept version, the newest one when none is named, and stops automatic updates for it. */
    String rollback(String name, String backup) throws IOException, Refused {
        synchronized (scanning) {
            InstalledPlugin plugin = find(name).plugin();
            List<String> kept = installer.backups(plugin);
            String chosen = backup == null && !kept.isEmpty() ? kept.get(0) : backup;
            if (chosen == null || !kept.contains(chosen)) {
                throw new Refused("There is no such earlier version of " + plugin.name() + ".");
            }
            installer.rollback(plugin, chosen);
            if (settings.policy(plugin.name()) == Settings.Policy.AUTO) {
                settings.policy(plugin.name(), Settings.Policy.NOTIFY);
            }
            log.info(plugin.name() + " goes back to " + chosen + " with the next restart.");
            return chosen;
        }
    }

    /** With no name the general rule changes; "default" makes a plugin follow it again. */
    void policy(String name, String policy) throws IOException, Refused {
        Settings.Policy value = null;
        if (!"default".equalsIgnoreCase(policy) || name == null) {
            try {
                value = Settings.Policy.valueOf(String.valueOf(policy).toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException unknown) {
                throw new Refused("The rule must be auto, notify or ignore.");
            }
        }
        if (name == null) {
            settings.general(value);
        } else {
            settings.policy(find(name).plugin().name(), value);
        }
    }

    /** Says where a plugin comes from. Takes a page address or "modrinth:slug"; empty searches again. */
    void source(String name, String source) throws IOException, Refused {
        synchronized (scanning) {
            InstalledPlugin plugin = find(name).plugin();
            String chosen = null;
            if (source != null && !source.isBlank()) {
                String address = Sites.sourceOf(source);
                chosen = address != null ? address : source.trim();
                if (!Sites.SOURCE.matcher(chosen).matches()) {
                    throw new Refused("Give the plugin's page on Modrinth, Hangar, GitHub or SpigotMC.");
                }
                if (sites.load(chosen) == null) {
                    throw new Refused("That page does not exist.");
                }
            }
            settings.source(plugin.name(), chosen);
            Finding fresh = scanner.scan(List.of(plugin), settings.sources(), done -> { }).get(0);
            changes.remove(plugin.name());
            findings = findings.stream().map(old -> old.plugin().name().equals(plugin.name()) ? fresh : old).toList();
        }
    }

    void restart() throws Refused {
        if (!canRestart()) {
            throw new Refused("Restarting from here is switched off. It can be turned on under Settings on the web page.");
        }
        synchronized (this) {
            if (restarting) {
                return;
            }
            restarting = true;
        }
        log.info("Restart requested.");
        runtime.restart();
    }

    private boolean canRestart() {
        return settings.restart(runtime.restartAllowed());
    }

    void allowRestart(boolean allowed) throws IOException {
        settings.allowRestart(allowed);
    }

    /** Keeps up with the log, so that nothing is missed when the server starts a new file. */
    void readLog() {
        serverLog.read();
    }

    /** The errors in the log, by plugin. Those of no known plugin are under "". */
    private Map<String, List<ServerLog.Problem>> problems() {
        List<InstalledPlugin> plugins = installed();
        return serverLog.read().stream().collect(Collectors.groupingBy(
                problem -> String.valueOf(Objects.requireNonNullElse(problem.owner(plugins), ""))));
    }

    /** What went wrong since the server started: for one plugin, for "" the rest, or for null everything. */
    JsonObject errors(String name) throws Refused {
        String wanted = name == null || name.isEmpty() ? name : find(name).plugin().name();
        JsonArray list = new JsonArray();
        problems().forEach((owner, problems) -> {
            if (wanted == null || wanted.equals(owner)) {
                problems.forEach(problem -> {
                    JsonObject json = problem.json();
                    json.addProperty("plugin", owner.isEmpty() ? null : owner);
                    list.add(json);
                });
            }
        });
        JsonArray stopped = new JsonArray();
        findings.stream().map(finding -> finding.plugin().name())
                .filter(plugin -> wanted == null || wanted.equals(plugin))
                .filter(plugin -> !"running".equals(runtime.state(plugin)))
                .forEach(plugin -> stopped.add(Json.object("plugin", plugin, "state", runtime.state(plugin))));
        return Json.object("since", runtime.started(), "log_readable", serverLog.readable(), "not_running", stopped,
                "errors", list);
    }

    /** The authors' notes for the versions between the installed one and the newest, or for the installed one. */
    JsonObject changes(String name) throws IOException, Refused {
        Finding finding = find(name);
        String plugin = finding.plugin().name();
        if (!finding.confirmed()) {
            throw new Refused("The page of " + plugin + " is not known for certain, so its notes are not shown.");
        }
        JsonObject known = changes.get(plugin);
        if (known != null) {
            return known;
        }
        Release target = finding.update(server.minecraft(), prereleases);
        String about = "update";
        if (target == null) {
            target = finding.tooNew(server.minecraft(), prereleases);
            about = "not_for_this_server";
        }
        if (target == null) {
            target = finding.installed();
            about = "installed";
        }
        // One version number can be several files, each for other Minecraft versions, with the same notes.
        Map<String, Release> byNumber = new LinkedHashMap<>();
        if (target != null) {
            byNumber.put(target.version(), target);
            if (!about.equals("installed")) {
                finding.until(target).forEach(release -> byNumber.putIfAbsent(release.version(), release));
            }
        }
        List<Release> wanted = byNumber.values().stream().limit(MOST_CHANGES).toList();
        JsonArray list = new JsonArray();
        for (Release release : sites.withNotes(finding.listing(), wanted)) {
            String notes = release.notes();
            list.add(Json.object("version", release.version(), "published", release.published(), "page", release.page(),
                    "notes", notes.length() > MOST_NOTES ? notes.substring(0, MOST_NOTES) + "…" : notes));
        }
        JsonObject answer = Json.object("name", plugin, "installed", finding.plugin().version(), "about", about,
                "versions", list, "left_out", byNumber.size() - wanted.size());
        changes.put(plugin, answer);
        return answer;
    }

    List<String> names() {
        return findings.stream().map(finding -> finding.plugin().name()).toList();
    }

    int updateCount() {
        return (int) findings.stream().filter(finding ->
                settings.policy(finding.plugin().name()) != Settings.Policy.IGNORE
                        && finding.update(server.minecraft(), prereleases) != null).count();
    }

    JsonObject overview() throws IOException {
        Map<String, InstalledPlugin> staged = installer.staged();
        Map<String, List<ServerLog.Problem>> problems = problems();
        JsonArray list = new JsonArray();
        for (Finding finding : findings) {
            JsonObject json = describe(finding, staged);
            String name = finding.plugin().name();
            json.addProperty("state", runtime.state(name));
            json.addProperty("error_count", problems.getOrDefault(name, List.of()).size());
            list.add(json);
        }
        return Json.object("checked", checked, "checking", busy, "looked", looked, "to_look", toLook,
                "check_error", checkError, "started", runtime.started(), "restarting", restarting,
                "log_readable", serverLog.readable(), "other_error_count", problems.getOrDefault("", List.of()).size(),
                "general_policy", settings.general().name().toLowerCase(Locale.ROOT),
                "can_restart", canRestart(), "server", serverJson(), "plugins", list);
    }

    private JsonObject serverJson() {
        Paper.Build newest = builds.get(server.minecraft());
        JsonArray newer = new JsonArray();
        for (String version : newerVersions) {
            newer.add(upgrade(version, false));
        }
        return Json.object("software", server.software(), "minecraft", server.minecraft(), "build", server.build(),
                "java", server.java(), "newest_build", newest == null ? null : newest.number(),
                "newest_build_channel", newest == null ? null : newest.channel(),
                "image_version", server.imageVersion(), "newer_versions", newer, "error", paperError);
    }

    /** Whether the server can move to a Minecraft version, judged by what each plugin declares. */
    JsonObject upgrade(String minecraft, boolean details) {
        Map<Finding.Support, List<Finding>> groups = new TreeMap<>();
        for (Finding.Support support : Finding.Support.values()) {
            groups.put(support, findings.stream().filter(f -> f.support(minecraft) == support).toList());
        }
        Paper.Build build = builds.get(minecraft);
        String verdict;
        if (build == null) {
            verdict = "no_server_build";
        } else if (!build.stable()) {
            verdict = "server_not_stable";
        } else if (build.java() > server.java()) {
            verdict = "needs_java";
        } else if (!groups.get(Finding.Support.NOT_DECLARED).isEmpty()) {
            verdict = "wait";
        } else if (!groups.get(Finding.Support.UNKNOWN).isEmpty()) {
            verdict = "check_unknown";
        } else {
            verdict = groups.get(Finding.Support.AFTER_UPDATE).isEmpty() ? "ready" : "ready_after_updates";
        }
        JsonObject answer = Json.object("minecraft", minecraft, "verdict", verdict,
                "paper_build", build == null ? null : build.number(), "paper_channel", build == null ? null : build.channel(),
                "java_needed", build == null || build.java() == 0 ? null : build.java());
        groups.forEach((support, members) -> {
            String key = support.name().toLowerCase(Locale.ROOT);
            answer.addProperty(key + "_count", members.size());
            if (details) {
                JsonArray names = new JsonArray();
                members.forEach(f -> names.add(Json.object("name", f.plugin().name(),
                        "highest_declared", f.confirmed() ? f.highestDeclared() : null)));
                answer.add(key, names);
            }
        });
        return answer;
    }

    private JsonObject describe(Finding finding, Map<String, InstalledPlugin> staged) {
        InstalledPlugin plugin = finding.plugin();
        Listing listing = finding.listing();
        Release update = finding.update(server.minecraft(), prereleases);
        InstalledPlugin waiting = staged.get(plugin.name());
        Openness openness = finding.confirmed() ? Openness.of(listing) : Openness.UNKNOWN;
        JsonObject json = Json.object("name", plugin.name(), "version", plugin.version(),
                "description", plugin.description(), "file", plugin.file().getFileName(),
                "policy", settings.policy(plugin.name()).name().toLowerCase(Locale.ROOT),
                "own_policy", settings.hasOwnPolicy(plugin.name()),
                "found_by", finding.how(), "confirmed", finding.confirmed(),
                "source", listing == null ? null : listing.source(), "page", listing == null ? null : listing.page(),
                "page_title", listing == null ? null : listing.title(),
                "open_source", openness.key(), "license", listing == null ? null : license(listing),
                "code", finding.confirmed() ? listing.code() : null,
                "supports_server", finding.support(server.minecraft()).name().toLowerCase(Locale.ROOT),
                "highest_minecraft", finding.confirmed() ? finding.highestDeclared() : null,
                "waiting", waiting == null ? null : waiting.version(), "error", finding.error());
        json.add("update", release(update, finding));
        json.add("not_for_this_server", release(finding.tooNew(server.minecraft(), prereleases), finding));
        json.add("earlier_versions", Json.array(installer.backups(plugin)));
        return json;
    }

    private static String license(Listing listing) {
        String id = listing.license();
        boolean useful = id != null && !id.startsWith("LicenseRef") && !id.equals("NOASSERTION");
        return useful ? id : listing.licenseName();
    }

    private static JsonObject release(Release release, Finding finding) {
        return release == null ? null : Json.object("version", release.version(), "published", release.published(),
                "page", release.page(), "prerelease", release.prerelease(), "installable", finding.installable(release),
                "minecraft", Json.array(release.minecraft()));
    }
}
