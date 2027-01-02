package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
    /** Cloudflare, which many pages are behind, lets no more than this through. */
    static final long MOST_UPLOAD = 100L * 1000 * 1000;
    static final String TOO_LARGE = "The file is larger than 100 MB.";

    private final Path plugins;
    private final Server server;
    private final Scanner scanner;
    private final Sites sites;
    private final Paper paper;
    private final Catalog catalog;
    /** Plugins installed from here since the server started, which it has not loaded yet. */
    private final Set<String> added = ConcurrentHashMap.newKeySet();
    private final Installer installer;
    private final Settings settings;
    private static final Duration LATE_FILES = Duration.ofMinutes(5);
    private volatile Instant nextLook = Instant.EPOCH;
    /** What config.yml says, for as long as nobody chose a channel. */
    private final Channel configured;
    private final Logger log;
    private final ServerLog serverLog;
    /** Null when the server version cannot be chosen from here. */
    private final VersionFile versionFile;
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

    Manager(Path plugins, Server server, Scanner scanner, Sites sites, Paper paper, Catalog catalog, Installer installer,
            Settings settings, Channel configured, Runtime runtime, ServerLog serverLog, VersionFile versionFile, Logger log) {
        this.plugins = plugins;
        this.server = server;
        this.scanner = scanner;
        this.sites = sites;
        this.paper = paper;
        this.catalog = catalog;
        this.installer = installer;
        this.settings = settings;
        this.configured = configured;
        this.runtime = runtime;
        this.serverLog = serverLog;
        this.versionFile = versionFile;
        this.log = log;
    }

    /** Asks every site again, then downloads what is set to update by itself. */
    void check() throws IOException {
        check(Instant.now().minusSeconds(60));
    }

    /** The checks nobody asked for. Several restarts in a row do not use up what GitHub allows. */
    void checkOnSchedule() throws IOException {
        check(Instant.now().minus(Duration.ofMinutes(50)));
    }

    private void check(Instant oldest) throws IOException {
        synchronized (scanning) {
            sites.github().accept(oldest);
            busy = true;
            try {
                looked = 0;
                List<InstalledPlugin> found = InstalledPlugin.scan(plugins);
                toLook = found.size();
                List<Finding> before = findings;
                findings = scanner.scan(found, settings, done -> looked = done).stream()
                        .map(finding -> keepWhatWasKnown(finding, before)).toList();
                sites.github().save();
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

    /** When a site does not answer, what it said before is better than nothing. */
    private Finding keepWhatWasKnown(Finding now, List<Finding> before) {
        if (now.listing() != null || now.error() == null) {
            return now;
        }
        String chosen = settings.sources().get(now.plugin().name());
        return before.stream().filter(old -> old.listing() != null && old.plugin().sha256().equals(now.plugin().sha256())
                        && old.plugin().name().equals(now.plugin().name()) && (chosen == null || chosen.equalsIgnoreCase(old.listing().source())))
                .findFirst().map(old -> new Finding(now.plugin(), old.listing(), old.how(), now.error(), old.moved())).orElse(now);
    }

    /** A release on GitHub often gets its file only some minutes after it is published. */
    void lookForLateFiles() {
        Instant now = Instant.now();
        if (busy || now.isBefore(nextLook)) {
            return;
        }
        nextLook = now.plus(LATE_FILES);
        synchronized (scanning) {
            for (Finding finding : findings) {
                Release update = finding.update(server.minecraft(), channel(finding));
                if (finding.confirmed() && fileMissing(finding, update) && update.published().isAfter(now.minus(Duration.ofHours(2)))) {
                    sites.github().accept(now);
                    lookAgain(finding.plugin());
                }
            }
        }
    }

    private static boolean fileMissing(Finding finding, Release release) {
        return release != null && release.url() == null && finding.listing().source().startsWith("github:");
    }

    /** An empty token goes back to the one in config.yml, if there is one. */
    void githubToken(String token) throws IOException, Refused {
        String given = token == null || token.isBlank() ? null : token.trim();
        if (given != null && !given.matches("[!-~]{20,1000}")) {
            throw new Refused("That does not look like a GitHub token.");
        }
        Http http = sites.github().http();
        if (given != null && !http.accepts(given)) {
            throw new Refused("GitHub does not accept that token.");
        }
        settings.githubToken(given);
        http.githubToken(given);
        sites.github().forgetMissing();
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
            String name = finding.plugin().name();
            // Only a channel chosen here lets betas in with nobody looking, not the one in config.yml.
            Channel chosen = settings.channel(name);
            Channel channel = chosen == null ? Channel.STABLE : chosen;
            Release update = finding.update(server.minecraft(), channel);
            if (settings.policy(name) != Settings.Policy.AUTO || !finding.automatic(update, server.minecraft(), channel)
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
                        && finding.installable(finding.update(server.minecraft(), channel(finding)))).forEach(wanted::add);
            } else {
                for (String name : names) {
                    wanted.add(find(name));
                }
            }
            JsonArray results = new JsonArray();
            for (Finding finding : wanted) {
                Release update = finding.update(server.minecraft(), channel(finding));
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

    JsonObject search(String text, String category, String order, boolean anyVersion, int page) throws IOException {
        JsonObject found = catalog.search(text == null ? "" : text.trim(), category, order,
                anyVersion ? null : server.minecraft(), Math.max(0, Math.min(page, Catalog.MOST_PAGES - 1)));
        for (JsonElement plugin : Json.list(found, "plugins")) {
            plugin.getAsJsonObject().addProperty("installed", has(Json.text(plugin, "source"), Json.text(plugin, "title")));
        }
        return found;
    }

    private boolean has(String source, String title) {
        return findings.stream().anyMatch(finding -> finding.confirmed() && finding.listing().source().equalsIgnoreCase(source)
                || Catalog.plain(finding.plugin().name()).equals(Catalog.plain(title)));
    }

    /** Everything to show about a plugin before it is installed. */
    JsonObject about(String source) throws IOException, Refused {
        Listing listing = offered(source);
        JsonObject about = catalog.about(source);
        if (about == null) {
            throw new Refused("That page does not exist.");
        }
        Release release = suitable(listing);
        about.addProperty("source", listing.source());
        about.addProperty("title", listing.title());
        about.addProperty("page", listing.page());
        about.addProperty("license", license(listing));
        about.addProperty("open_source", Openness.of(listing).key());
        about.addProperty("code", listing.code());
        about.addProperty("installed", has(listing.source(), listing.title()));
        about.addProperty("highest_minecraft", new Finding(null, listing, "chosen", null).highestDeclared());
        about.add("release", release == null ? null : Json.object("version", release.version(),
                "published", release.published(), "page", release.page(), "channel", release.channel().key()));
        return about;
    }

    private Listing offered(String source) throws IOException, Refused {
        if (!Catalog.covers(source)) {
            throw new Refused("Only plugins on Modrinth and Hangar can be installed from here.");
        }
        return page(source, null);
    }

    private Listing page(String source, InstalledPlugin plugin) throws IOException, Refused {
        Listing listing = sites.load(source, plugin);
        if (listing == null) {
            throw new Refused(!source.startsWith("github:") ? "That page does not exist."
                    : sites.github().http().hasGithubToken()
                    ? "GitHub shows no such repository. If it is private, the token under Settings needs access to it."
                    : "GitHub shows no such repository. If it is private, add a token under Settings first.");
        }
        return listing;
    }

    /** As strict as an automatic update, because nobody has tried the plugin on this server yet. */
    private Release suitable(Listing listing) {
        return listing.releases().stream().filter(release -> generalChannel().takes(release.channel())
                && release.hash() != null && Http.downloadable(release.url()) && release.declares(server.minecraft()))
                .max(Comparator.comparing(Release::published)).orElse(null);
    }

    /** GitHub does not say which Minecraft versions a release is for. The file itself is still checked before it is kept. */
    private Release newestOnGithub(Listing listing) throws Refused {
        return listing.releases().stream().filter(release -> generalChannel().takes(release.channel())
                && release.hash() != null && Http.downloadable(release.url()))
                .max(Comparator.comparing(Release::published))
                .orElseThrow(() -> new Refused(listing.source().substring(7) + " has no release with one .jar file to install."));
    }

    /**
     * Downloads a plugin that is not installed yet. The server loads it when it next starts.
     *
     * @param page an address, or "modrinth:slug" and the like
     */
    JsonObject install(String page) throws IOException, Refused {
        synchronized (scanning) {
            String source = chosen(String.valueOf(page));
            boolean github = source.startsWith("github:");
            if (github) {
                sites.github().accept(Instant.now());
            }
            Listing listing = github ? page(source, null) : offered(source);
            Release release = github ? newestOnGithub(listing) : suitable(listing);
            if (release == null) {
                throw new Refused("No version of " + listing.title() + " can be installed on Minecraft " + server.minecraft() + ".");
            }
            InstalledPlugin plugin;
            try {
                plugin = installer.add(release, plugins);
            } catch (Installer.Missing needs) {
                return Json.object("name", listing.title(), "installed", false, "problem", needs.getMessage(),
                        "missing", Json.array(needs.plugins));
            } catch (Installer.Present there) {
                // Put in by hand before. The file shows that the page is the right one.
                if (github && findings.stream().anyMatch(finding -> finding.plugin().name().equals(there.plugin) && !finding.confirmed())) {
                    source(there.plugin, listing.source());
                    return Json.object("name", there.plugin, "installed", false, "followed", true);
                }
                return Json.object("name", listing.title(), "installed", false, "problem", there.getMessage());
            } catch (IOException failed) {
                return Json.object("name", listing.title(), "installed", false, "problem", failed.getMessage());
            }
            settings.source(plugin.name(), listing.source());
            welcome(plugin);
            log.info(plugin.name() + " " + release.version() + " was installed on request and starts with the next restart.");
            return Json.object("name", plugin.name(), "version", release.version(), "installed", true);
        }
    }

    private void welcome(InstalledPlugin plugin) {
        added.add(plugin.name());
        List<Finding> all = new ArrayList<>(findings);
        all.removeIf(finding -> finding.plugin().name().equalsIgnoreCase(plugin.name()));
        all.addAll(scanner.scan(List.of(plugin), settings, done -> { }));
        all.sort(Comparator.comparing(finding -> finding.plugin().name(), String.CASE_INSENSITIVE_ORDER));
        findings = List.copyOf(all);
    }

    /** Takes a plugin's file: a new plugin, or another version of an installed one. Both start with the next restart. */
    JsonObject upload(InputStream file) throws IOException, Refused {
        Path jar = installer.room();
        try {
            Http.copy(file, jar, MOST_UPLOAD, TOO_LARGE);
            InstalledPlugin given;
            try {
                given = InstalledPlugin.read(jar);
            } catch (IOException | RuntimeException damaged) {
                given = null;
            }
            if (given == null) {
                throw new Refused("That file is not a plugin for this server.");
            }
            synchronized (scanning) {
                return take(jar, given);
            }
        } finally {
            Files.deleteIfExists(jar);
        }
    }

    private JsonObject take(Path jar, InstalledPlugin given) throws IOException {
        InstalledPlugin current = InstalledPlugin.scan(plugins).stream()
                .filter(plugin -> plugin.name().equalsIgnoreCase(given.name())).findFirst().orElse(null);
        try {
            if (current == null) {
                welcome(installer.add(jar, plugins));
            } else if (current.sha256().equals(given.sha256())) {
                // Nothing else may replace the file that was asked for.
                installer.cancel(current.name());
            } else {
                installer.stage(current, jar, InstalledPlugin.scan(plugins));
                boolean back = Versions.comparable(current.version(), given.version())
                        && Versions.compare(given.version(), current.version()) < 0;
                if (back && settings.policy(current.name()) == Settings.Policy.AUTO) {
                    settings.policy(current.name(), Settings.Policy.NOTIFY);
                }
            }
        } catch (Installer.Missing needs) {
            return Json.object("name", given.name(), "version", given.version(), "taken", false, "problem", needs.getMessage(),
                    "missing", Json.array(needs.plugins));
        } catch (IOException failed) {
            return Json.object("name", given.name(), "version", given.version(), "taken", false, "problem", failed.getMessage());
        }
        log.info(given.name() + " " + given.version() + " was uploaded and starts with the next restart.");
        return Json.object("name", given.name(), "version", given.version(), "taken", true,
                "replaces", current == null ? null : current.version(),
                "same", current != null && current.sha256().equals(given.sha256()));
    }

    /** "new" is for plugins that were installed from here and wait for the restart. */
    private String state(String plugin) {
        String state = runtime.state(plugin);
        return state.equals("not_loaded") && added.contains(plugin) ? "new" : state;
    }

    void cancel(String name) throws IOException, Refused {
        synchronized (scanning) {
            InstalledPlugin plugin = find(name).plugin();
            if (state(plugin.name()).equals("new")) {
                installer.cancel(plugin.name());
                Files.deleteIfExists(plugin.file());
                added.remove(plugin.name());
                settings.source(plugin.name(), null);
                settings.policy(plugin.name(), null);
                findings = findings.stream().filter(finding -> finding.plugin() != plugin).toList();
                return;
            }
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

    private Channel channel(Finding finding) {
        Channel chosen = settings.channel(finding.plugin().name());
        return chosen == null ? configured : chosen;
    }

    private Channel generalChannel() {
        return settings.generalChannel() == null ? configured : settings.generalChannel();
    }

    /**
     * Chooses which versions a plugin takes.
     *
     * @param name        null for all plugins that do not have their own channel
     * @param wanted      stable, beta or alpha; for one plugin also default
     * @param everyPlugin without a name: also for the plugins that have their own
     */
    void channel(String name, String wanted, boolean everyPlugin) throws IOException, Refused {
        synchronized (scanning) {
            if (name == null) {
                settings.generalChannel(channelOf(wanted), everyPlugin);
            } else {
                settings.channel(find(name).plugin().name(), "default".equals(wanted) ? null : channelOf(wanted));
            }
            changes.clear();
        }
    }

    /** Chooses which Paper builds count as good enough to move to. */
    void serverChannel(String wanted) throws IOException, Refused {
        settings.serverChannel(channelOf(wanted));
    }

    private static Channel channelOf(String wanted) throws Refused {
        for (Channel channel : Channel.values()) {
            if (channel.key().equals(wanted)) {
                return channel;
            }
        }
        throw new Refused("The channel must be stable, beta or alpha.");
    }

    /** The forks on GitHub of a plugin's code. For one that follows a fork, those of the original. */
    JsonObject forks(String name) throws IOException, Refused {
        Finding finding = find(name);
        String original = settings.original(finding.plugin().name());
        Listing listing = original != null ? sites.load(original) : finding.confirmed() ? finding.listing() : null;
        String code = listing == null ? null : Sites.codeOf(listing);
        if (code == null) {
            throw new Refused("The code of " + finding.plugin().name() + " is not on GitHub, so its forks are not known.");
        }
        return Json.object("name", finding.plugin().name(), "code", "https://github.com/" + code, "forks", sites.forks(code, finding.plugin()));
    }

    /** Takes a plugin's versions from a fork: its page, or a source given by forks. Empty goes back to the original. */
    void follow(String name, String fork) throws IOException, Refused {
        synchronized (scanning) {
            Finding finding = find(name);
            InstalledPlugin plugin = finding.plugin();
            String original = settings.original(plugin.name());
            if (fork == null || fork.isBlank()) {
                if (original == null) {
                    throw new Refused(plugin.name() + " does not follow a fork.");
                }
                settings.leaveFork(plugin);
            } else {
                if (!finding.confirmed()) {
                    throw new Refused("Its page was only guessed from the name. Confirm the page first.");
                }
                Listing listing = page(chosen(fork), plugin);
                if (listing.releases().stream().noneMatch(release -> Http.downloadable(release.url()))) {
                    throw new Refused("That fork has no version that can be installed from here.");
                }
                String before = original != null ? original : finding.listing().source();
                if (listing.source().equalsIgnoreCase(before)) {
                    throw new Refused("That is the page of the original.");
                }
                settings.follow(plugin, before, listing.source());
            }
            // What is waiting came from the page it had until now.
            if (!added.contains(plugin.name())) {
                installer.cancel(plugin.name());
            }
            lookAgain(plugin);
        }
    }

    private static String chosen(String source) throws Refused {
        String address = Sites.sourceOf(source);
        String chosen = address != null ? address : source.trim();
        if (!Sites.SOURCE.matcher(chosen).matches()) {
            throw new Refused("Give the plugin's page on Modrinth, Hangar, GitHub or SpigotMC.");
        }
        return chosen;
    }

    private void lookAgain(InstalledPlugin plugin) {
        Finding fresh = scanner.scan(List.of(plugin), settings, done -> { }).get(0);
        changes.remove(plugin.name());
        findings = findings.stream().map(old -> old.plugin().name().equals(plugin.name()) ? fresh : old).toList();
    }

    /** Says where a plugin comes from. Takes a page address or "modrinth:slug"; empty searches again. */
    void source(String name, String source) throws IOException, Refused {
        synchronized (scanning) {
            InstalledPlugin plugin = find(name).plugin();
            String chosen = null;
            if (source != null && !source.isBlank()) {
                chosen = chosen(source);
                page(chosen, plugin);
            }
            settings.source(plugin.name(), chosen);
            lookAgain(plugin);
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
                .filter(plugin -> !List.of("running", "new").contains(state(plugin)))
                .forEach(plugin -> stopped.add(Json.object("plugin", plugin, "state", state(plugin))));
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
        Release target = finding.update(server.minecraft(), channel(finding));
        String about = "update";
        if (target == null) {
            target = finding.tooNew(server.minecraft(), channel(finding));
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
            list.add(Json.object("version", release.version(), "channel", release.channel().key(),
                    "published", release.published(), "page", release.page(), "notes", notes.length() > MOST_NOTES ? notes.substring(0, MOST_NOTES) + "…" : notes));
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
                        && finding.update(server.minecraft(), channel(finding)) != null).count();
    }

    JsonObject overview() throws IOException {
        Map<String, InstalledPlugin> staged = installer.staged();
        Map<String, List<ServerLog.Problem>> problems = problems();
        JsonArray list = new JsonArray();
        for (Finding finding : findings) {
            JsonObject json = describe(finding, staged);
            String name = finding.plugin().name();
            json.addProperty("state", state(name));
            json.addProperty("error_count", problems.getOrDefault(name, List.of()).size());
            list.add(json);
        }
        return Json.object("checked", checked, "checking", busy, "looked", looked, "to_look", toLook,
                "check_error", checkError, "started", runtime.started(), "restarting", restarting,
                "log_readable", serverLog.readable(), "other_error_count", problems.getOrDefault("", List.of()).size(),
                "github", Json.object("has_token", sites.github().http().hasGithubToken(),
                "own_token", settings.githubToken() != null, "limited_until", sites.github().http().limitedUntil()),
                "general_policy", settings.general().name().toLowerCase(Locale.ROOT),
                "general_channel", generalChannel().key(),
                "can_restart", canRestart(), "server", serverJson(), "plugins", list);
    }

    /** The builds of this Minecraft version or a newer one, to choose from. */
    JsonObject builds(String minecraft) throws IOException, Refused {
        checkVersion(minecraft);
        return Json.object("minecraft", minecraft, "builds", paper.builds(minecraft));
    }

    private void checkVersion(String minecraft) throws Refused {
        if (minecraft == null || !minecraft.matches("\\d+(\\.\\d+){1,2}")) {
            throw new Refused("Give a Minecraft version such as " + server.minecraft() + ".");
        }
        if (Versions.compare(minecraft, server.minecraft()) < 0) {
            throw new Refused("The worlds are already on " + server.minecraft() + " and cannot go back to an older version.");
        }
    }

    /**
     * Chooses what the next start installs.
     *
     * @param minecraft a version, or "latest" to always move to the newest stable one
     * @param build     null for the newest build
     */
    JsonObject chooseServer(String minecraft, Integer build) throws IOException, Refused {
        if (versionFile == null) {
            throw new Refused("The server version cannot be chosen from here. See the Docker part of Pluginarr's README.");
        }
        VersionFile.Choice choice;
        if ("latest".equalsIgnoreCase(minecraft)) {
            if (build != null) {
                throw new Refused("A build belongs to one Minecraft version. Give that version too.");
            }
            choice = new VersionFile.Choice(VersionFile.LATEST, null);
        } else {
            checkVersion(minecraft);
            Paper.Build newest = paper.latest(minecraft);
            if (newest == null) {
                throw new Refused("Paper has no build for Minecraft " + minecraft + ".");
            }
            if (newest.java() > server.java()) {
                throw new Refused("Minecraft " + minecraft + " needs Java " + newest.java() + " and the server runs Java "
                        + server.java() + ".");
            }
            if (build != null && (build < 1 || !paper.exists(minecraft, build))) {
                throw new Refused("Paper " + minecraft + " has no build " + build + ".");
            }
            choice = new VersionFile.Choice(minecraft, build);
        }
        versionFile.write(choice);
        log.info("The next start installs Paper " + choice.minecraft() + ", "
                + (build == null ? "newest build." : "build " + build + "."));
        return next();
    }

    /** What the next start installs, as far as that is known. */
    private JsonObject next() throws IOException {
        VersionFile.Choice choice = versionFile.read();
        boolean latest = choice.minecraft().equals(VersionFile.LATEST);
        return Json.object("minecraft", latest ? "latest" : choice.minecraft(), "build", choice.build(),
                "changes", !latest && (!choice.minecraft().equals(server.minecraft())
                        || choice.build() != null && choice.build() != server.build()));
    }

    private JsonObject serverJson() throws IOException {
        Paper.Build newest = builds.get(server.minecraft());
        JsonArray newer = new JsonArray();
        for (String version : newerVersions) {
            newer.add(upgrade(version, false));
        }
        return Json.object("software", server.software(), "minecraft", server.minecraft(), "build", server.build(),
                "java", server.java(), "newest_build", newest == null ? null : newest.number(),
                "newest_build_channel", newest == null ? null : newest.channel(), "accepts", settings.serverChannel().key(),
                "image_version", versionFile == null ? server.imageVersion() : versionFile.read().minecraft(),
                "next", versionFile == null ? null : next(), "newer_versions", newer, "error", paperError);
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
        } else if (!settings.serverChannel().takes(build.level())) {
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
        Release update = finding.update(server.minecraft(), channel(finding));
        InstalledPlugin waiting = staged.get(plugin.name());
        Release installed = finding.confirmed() ? finding.installed() : null;
        Openness openness = finding.confirmed() ? Openness.of(listing) : Openness.UNKNOWN;
        JsonObject json = Json.object("name", plugin.name(), "version", plugin.version(),
                "description", plugin.description(), "file", plugin.file().getFileName(),
                "policy", settings.policy(plugin.name()).name().toLowerCase(Locale.ROOT),
                "installed_published", installed == null ? null : installed.published(),
                "channel", channel(finding).key(), "own_channel", settings.hasOwnChannel(plugin.name()),
                "installed_channel", (installed == null ? Channel.of(plugin.version()) : installed.channel()).key(),
                "fork_of", settings.original(plugin.name()),
                "own_policy", settings.hasOwnPolicy(plugin.name()),
                "found_by", finding.how(), "confirmed", finding.confirmed(),
                "source", listing == null ? null : listing.source(), "page", listing == null ? null : listing.page(),
                "page_title", listing == null ? null : listing.title(),
                "open_source", openness.key(), "license", listing == null ? null : license(listing),
                "code", finding.confirmed() ? listing.code() : null,
                "private_repository", listing != null && listing.hidden(),
                "supports_server", finding.support(server.minecraft()).name().toLowerCase(Locale.ROOT),
                "highest_minecraft", finding.confirmed() ? finding.highestDeclared() : null,
                "waiting", waiting != null ? waiting.version()
                        : state(plugin.name()).equals("new") ? plugin.version() : null, "error", finding.error());
        json.add("update", release(update, finding));
        json.add("not_for_this_server", release(finding.tooNew(server.minecraft(), channel(finding)), finding));
        JsonObject newest = new JsonObject();
        for (Channel channel : Channel.values()) {
            Release release = finding.confirmed() ? finding.newestOf(channel, server.minecraft()) : null;
            newest.add(channel.key(), release == null ? null
                    : Json.object("version", release.version(), "published", release.published(), "page", release.page()));
        }
        json.add("newest", newest);
        json.add("earlier_versions", Json.array(installer.backups(plugin)));
        return json;
    }

    private static String license(Listing listing) {
        if (listing.hidden()) {
            return null;
        }
        String id = listing.license();
        boolean useful = id != null && !id.startsWith("LicenseRef") && !id.equals("NOASSERTION");
        if (useful || listing.licenseName() != null && !listing.licenseName().isBlank()) {
            return useful ? id : listing.licenseName();
        }
        return id != null && id.startsWith("LicenseRef-") ? id.substring(11).replace('-', ' ') : null;
    }

    private static JsonObject release(Release release, Finding finding) {
        return release == null ? null : Json.object("version", release.version(), "published", release.published(),
                "page", release.page(), "channel", release.channel().key(), "installable", finding.installable(release),
                "file_missing", fileMissing(finding, release),
                "minecraft", Json.array(release.minecraft()));
    }
}
