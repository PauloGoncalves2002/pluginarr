package io.github.paulogoncalves2002.pluginarr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Runs everything except the outside world: the sites are answered from memory. */
class ManagerTest {
    private static final String CDN = "https://cdn.modrinth.com/data/a/versions/b/alpha.jar";

    @TempDir
    Path folder;
    private Path plugins;
    private Path updates;
    private final FakeHttp http = new FakeHttp();
    private Manager manager;
    private Auth auth;
    private Path log;
    private int restarts;
    private final Manager.Runtime runtime = new Manager.Runtime() {
        @Override
        public String state(String plugin) {
            return plugin.equals("Guess") ? "disabled" : plugin.equals("Fresh") ? "not_loaded" : "running";
        }

        @Override
        public java.time.Instant started() {
            return java.time.Instant.EPOCH;
        }

        @Override
        public void restart() {
            restarts++;
        }

        @Override
        public boolean restartAllowed() {
            return false;
        }
    };

    private static byte[] jar(Path file, String name, String version, String extra) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry("plugin.yml"));
            zip.write(("name: " + name + "\nversion: '" + version + "'\nmain: a.B\n" + extra).getBytes(StandardCharsets.UTF_8));
        }
        return Files.readAllBytes(file);
    }

    private static String release(String id, String version, String day, String minecraft, String url, String hash) {
        return """
                {"id":"%s","version_number":"%s","version_type":"release","date_published":"%sT00:00:00Z",
                "game_versions":%s,"loaders":["paper"],"files":[{"primary":true,"url":"%s","hashes":{"sha512":"%s"}}]}"""
                .formatted(id, version, day, minecraft, url, hash);
    }

    private void modrinth(String slug, String license, String... releases) {
        http.answers.put("https://api.modrinth.com/v2/project/" + slug, """
                {"slug":"%s","title":"%s","license":{"id":"%s","name":""},"source_url":null}""".formatted(slug, slug, license));
        http.answers.put("https://api.modrinth.com/v2/project/" + slug + "/version?include_changelog=false&loaders="
                + Http.encode("[\"paper\",\"spigot\",\"bukkit\"]"), "[" + String.join(",", releases) + "]");
    }

    @BeforeEach
    void start() throws IOException {
        plugins = Files.createDirectories(folder.resolve("plugins"));
        updates = plugins.resolve("update");
        Path data = plugins.resolve("Pluginarr");
        log = folder.resolve("latest.log");
        jar(plugins.resolve("alpha-1.0.jar"), "Alpha", "1.0", "website: https://modrinth.com/plugin/alpha\n");
        jar(plugins.resolve("guess.jar"), "Guess", "1.0", "");
        jar(plugins.resolve("own.jar"), "Own Plugin", "1.0", "");
        Path next = folder.resolve("next.jar");
        http.files.put(CDN, jar(next, "Alpha", "1.1", ""));
        String hash = InstalledPlugin.hash(next, "SHA-512");
        modrinth("alpha", "MIT",
                release("r3", "1.2", "2026-03-01", "[\"26.4\"]", CDN, hash),
                release("r2", "1.1", "2026-02-01", "[\"26.3\",\"26.4\"]", CDN, hash),
                release("r1", "1.0", "2026-01-01", "[\"26.3\"]", CDN, "00"));
        modrinth("guess", "LicenseRef-All-Rights-Reserved",
                release("g2", "2.0", "2026-02-01", "[\"26.3\"]", CDN, hash));
        String paper = "https://fill.papermc.io/v3/projects/paper";
        http.answers.put(paper, "{\"versions\":{\"26\":[\"26.4\",\"26.4-rc-1\",\"26.3\"],\"1.21\":[\"1.21.4\"]}}");
        http.answers.put(paper + "/versions/26.4/builds/latest", "{\"id\":12,\"channel\":\"STABLE\"}");
        http.answers.put(paper + "/versions/26.3/builds/latest", "{\"id\":300,\"channel\":\"STABLE\"}");
        Sites sites = new Sites(http, "Paper", new GitHub(http, data.resolve("github.json")));
        manager = new Manager(plugins, new Manager.Server("Paper", "26.3", 278, 25, "LATEST"),
                new Scanner(sites, Map.of()), sites, new Paper(http), new Catalog(http, "Paper"),
                new Installer(http, updates, data.resolve("backups"), "26.3", 25, 2),
                new Settings(data.resolve("settings.json")), Channel.STABLE, runtime,
                new ServerLog(log, java.time.Clock.systemUTC()),
                VersionFile.of(Map.of("LOAD_ENV_FROM_FILE", folder + "/pluginarr-server.env", "TYPE", "paper"), "LATEST"),
                Logger.getAnonymousLogger());
        auth = new Auth(data.resolve("auth.json"));
        manager.check();
    }

    private JsonElement plugin(String name) throws IOException {
        return Json.list(manager.overview(), "plugins").stream()
                .filter(plugin -> name.equals(Json.text(plugin, "name"))).findFirst().orElseThrow();
    }

    @Test
    void findsTheUpdateForThisMinecraftVersion() throws IOException {
        JsonElement alpha = plugin("Alpha");
        assertEquals("1.1", Json.text(alpha, "update", "version"));
        assertEquals("1.2", Json.text(alpha, "not_for_this_server", "version"));
        assertEquals("open", Json.text(alpha, "open_source"));
        assertEquals("website", Json.text(alpha, "found_by"));
        assertEquals("unknown", Json.text(plugin("Own Plugin"), "supports_server"));
        assertNull(Json.at(plugin("Own Plugin"), "page"));
    }

    /** Some authors publish one version number as several files, each for other Minecraft versions. */
    @Test
    void offersTheOtherFileOfTheSameVersion() throws Exception {
        Path jar = plugins.resolve("alpha-1.0.jar");
        String mine = InstalledPlugin.hash(jar, "SHA-1");
        http.answers.put("https://api.modrinth.com/v2/version_files",
                "{\"" + mine + "\":{\"id\":\"old\",\"project_id\":\"alpha\"}}");
        modrinth("alpha", "MIT", release("new", "1.0", "2026-01-01", "[\"26.3\"]", CDN, "00"),
                release("old", "1.0", "2026-01-01", "[\"26.2\"]", CDN, "00"));
        manager.check();
        assertEquals("file", Json.text(plugin("Alpha"), "found_by"));
        assertEquals("after_update", Json.text(plugin("Alpha"), "supports_server"));
        assertEquals("1.0", Json.text(plugin("Alpha"), "update", "version"));
    }

    @Test
    void neverInstallsFromAGuessedPage() throws Exception {
        assertEquals("name", Json.text(plugin("Guess"), "found_by"));
        manager.policy(null, "auto");
        manager.check();
        assertFalse(Files.exists(updates.resolve("guess.jar")));
        assertFalse(Json.flag(manager.update(List.of("Guess")).get(0), "downloaded"));
        // Even when confirmed, a file that holds another plugin is refused.
        manager.source("Guess", "https://modrinth.com/plugin/guess");
        assertTrue(Json.text(manager.update(List.of("Guess")).get(0), "problem").contains("not the plugin Guess"));
        assertFalse(Files.exists(updates.resolve("guess.jar")));
    }

    @Test
    void updatesCancelsAndRollsBack() throws Exception {
        manager.update(null);
        assertEquals("1.1", Json.text(plugin("Alpha"), "waiting"));
        assertEquals("1.0", InstalledPlugin.read(plugins.resolve("alpha-1.0.jar")).version());
        manager.cancel("alpha");
        assertNull(Json.at(plugin("Alpha"), "waiting"));

        manager.update(List.of("Alpha"));
        // What the server does when it starts.
        Files.move(updates.resolve("alpha-1.0.jar"), plugins.resolve("alpha-1.0.jar"),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        manager.policy("Alpha", "auto");
        manager.check();
        assertEquals("1.1", Json.text(plugin("Alpha"), "version"));
        assertNull(Json.at(plugin("Alpha"), "update"));
        manager.rollback("Alpha", null);
        assertEquals("1.0", Json.text(plugin("Alpha"), "waiting"));
        assertEquals("notify", Json.text(plugin("Alpha"), "policy"));
        assertThrows(Manager.Refused.class, () -> manager.rollback("Alpha", "../../auth.json"));
    }

    @Test
    void refusesAFileThatWasChanged() throws Exception {
        http.files.put(CDN, jar(folder.resolve("evil.jar"), "Alpha", "1.1", "description: changed\n"));
        assertTrue(Json.text(manager.update(List.of("Alpha")).get(0), "problem").contains("not the one"));
        try (var files = Files.list(updates)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void updatesByItselfOnlyWhenAsked() throws Exception {
        assertNull(Json.at(plugin("Alpha"), "waiting"));
        manager.policy("Alpha", "auto");
        manager.check();
        assertEquals("1.1", Json.text(plugin("Alpha"), "waiting"));
    }

    @Test
    void judgesServerUpgrades() throws Exception {
        JsonObject answer = manager.upgrade("26.4", true);
        assertEquals("Alpha", Json.text(Json.list(answer, "after_update").get(0), "name"));
        assertEquals("check_unknown", Json.text(answer, "verdict"));
        List<JsonElement> newer = Json.list(manager.overview(), "server", "newer_versions");
        assertEquals(1, newer.size());
        assertEquals("no_server_build", Json.text(manager.upgrade("27.1", false), "verdict"));
    }

    @Test
    void restartsOnceAndOnlyWhenAllowed() throws Exception {
        assertThrows(Manager.Refused.class, manager::restart);
        manager.allowRestart(true);
        assertTrue(Json.flag(manager.overview(), "can_restart"));
        manager.restart();
        manager.restart();
        assertEquals(1, restarts);
        assertTrue(new Settings(plugins.resolve("Pluginarr/settings.json")).restart(false));
    }

    @Test
    void givesTheNotesOfEachVersionInBetween() throws Exception {
        modrinth("alpha", "MIT",
                release("r3", "1.2", "2026-03-01", "[\"26.4\"]", CDN, "00"),
                release("r2", "1.1", "2026-02-01", "[\"26.3\"]", CDN, "00"),
                release("r1b", "1.0.5", "2026-01-15", "[\"26.3\"]", CDN, "00"),
                release("r1", "1.0", "2026-01-01", "[\"26.3\"]", CDN, "00"));
        http.answers.put("https://api.modrinth.com/v2/versions?ids=" + Http.encode("[\"r2\",\"r1b\"]")
                + "&include_changelog=true", "[{\"id\":\"r1b\",\"changelog\":\"Small\"},{\"id\":\"r2\",\"changelog\":\"Big\"}]");
        manager.check();
        JsonObject changes = manager.changes("alpha");
        assertEquals("update", Json.text(changes, "about"));
        assertEquals(List.of("1.1 Big", "1.0.5 Small"), Json.list(changes, "versions").stream()
                .map(version -> Json.text(version, "version") + " " + Json.text(version, "notes")).toList());
        assertThrows(Manager.Refused.class, () -> manager.changes("Guess"));
    }

    @Test
    void saysWhichPluginAnErrorBelongsTo() throws Exception {
        Files.writeString(log, """
                [10:00:00] [Server thread/INFO]: [Alpha] Enabling Alpha v1.0
                [10:00:01] [Server thread/ERROR]: Error occurred while enabling Alpha v1.0 (Is it up to date?)
                java.lang.IllegalStateException: no 7
                \tat a.B.onEnable(B.java:3) ~[alpha-1.0.jar:?]
                \tat org.bukkit.X.y(X.java:1) ~[paper.jar:?]
                Caused by: java.lang.Error
                \t... 2 more
                [10:00:02] [Server thread/WARN]: [Alpha] Only advice
                [10:00:03] [Craft Scheduler Thread - 1/WARN]: java.lang.NullPointerException: x
                [10:00:03] [Craft Scheduler Thread - 1/WARN]: \tat c.D.e(D.java:1) ~[own.jar:?]
                [10:00:04] [Craft Scheduler Thread - 1/WARN]: java.lang.NullPointerException: x
                [10:00:04] [Craft Scheduler Thread - 1/WARN]: \tat c.D.e(D.java:1) ~[own.jar:?]
                [10:00:05] [Server thread/ERROR]: Could not load plugin 'broken.jar' in folder 'plugins'
                """);
        assertEquals("1", Json.text(plugin("Alpha"), "error_count"));
        assertEquals("disabled", Json.text(plugin("Guess"), "state"));
        JsonElement alpha = Json.list(manager.errors("alpha"), "errors").get(0);
        assertTrue(Json.text(alpha, "detail").contains("no 7") && Json.text(alpha, "detail").contains("2 more"));
        JsonElement own = Json.list(manager.errors("Own Plugin"), "errors").get(0);
        assertEquals("2", Json.text(own, "count"));
        assertEquals(1, Json.list(manager.errors(""), "errors").size());
        assertEquals("Guess", Json.text(Json.list(manager.errors(null), "not_running").get(0), "plugin"));

        // Later lines are added to what is known, also after the server starts a new file.
        Files.writeString(log, "[10:01:00] [Server thread/ERROR]: [Alpha] Again\n[10:01:01] [Server", java.nio.file.StandardOpenOption.APPEND);
        assertEquals("2", Json.text(plugin("Alpha"), "error_count"));
        Files.writeString(log, "[00:00:00] [Server thread/ERROR]: [Alpha] New day\n");
        assertEquals("3", Json.text(plugin("Alpha"), "error_count"));
        assertEquals(4, Json.list(new Mcp(manager, "test").handle("""
                {"jsonrpc":"2.0","id":1,"method":"tools/list"}""", name -> null).body(), "result", "tools").stream()
                .filter(tool -> List.of("plugin_changes", "list_errors", "restart_server", "list_plugins")
                        .contains(Json.text(tool, "name"))).count());
    }

    private void offer(String depends) throws IOException {
        Path file = folder.resolve("fresh.jar");
        String url = "https://cdn.modrinth.com/data/f/versions/1/fresh.jar";
        http.files.put(url, jar(file, "Fresh", "2.0", depends));
        String hash = InstalledPlugin.hash(file, "SHA-512");
        modrinth("fresh", "MIT", release("f2", "2.1", "2026-03-01", "[\"26.4\"]", url, hash),
                release("f1", "2.0", "2026-02-01", "[\"26.3\"]", url, hash));
    }

    @Test
    void installsANewPluginAndTakesItBack() throws Exception {
        offer("");
        assertEquals("2.0", Json.text(manager.about("modrinth:fresh"), "release", "version"));
        assertTrue(Json.flag(manager.install("modrinth:fresh"), "installed"));
        Path file = plugins.resolve("Fresh-2.0.jar");
        assertTrue(Files.exists(file));
        assertEquals("new", Json.text(plugin("Fresh"), "state"));
        assertEquals("2.0", Json.text(plugin("Fresh"), "waiting"));
        assertEquals("modrinth:fresh", Json.text(plugin("Fresh"), "source"));
        assertTrue(Json.text(manager.install("modrinth:fresh"), "problem").contains("already installed"));
        manager.check();
        assertEquals("new", Json.text(plugin("Fresh"), "state"));
        manager.cancel("Fresh");
        assertFalse(Files.exists(file));
        assertFalse(manager.names().contains("Fresh"));
    }

    @Test
    void refusesNewPluginsThatCannotRun() throws Exception {
        offer("depend: [Vault, Alpha]\n");
        JsonObject answer = manager.install("modrinth:fresh");
        assertFalse(Json.flag(answer, "installed"));
        assertEquals(List.of("Vault"), Json.strings(answer, "missing"));
        assertFalse(Files.exists(plugins.resolve("Fresh-2.0.jar")));
        assertThrows(Manager.Refused.class, () -> manager.install("github:a/b"));
        assertThrows(Manager.Refused.class, () -> manager.install("../x"));
        assertThrows(Manager.Refused.class, () -> manager.install("modrinth:nothing"));
        offer("api-version: '26.4'\n");
        assertTrue(Json.text(manager.install("modrinth:fresh"), "problem").contains("26.4"));
        http.files.put("https://cdn.modrinth.com/data/f/versions/1/fresh.jar", new byte[] {1});
        assertTrue(Json.text(manager.install("modrinth:fresh"), "problem").contains("not the one"));
        try (var files = Files.list(updates)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void searchesBothSites() throws Exception {
        String facets = "[[\"project_type:plugin\"],[\"categories:paper\",\"categories:spigot\",\"categories:bukkit\"],"
                + "[\"categories:economy\"],[\"versions:26.3\"]]";
        http.answers.put("https://api.modrinth.com/v2/search?query=a%20b&index=downloads&limit=12&offset=0&facets="
                + Http.encode(facets), """
                {"hits":[{"slug":"alpha","title":"Alpha","downloads":5,"license":"MIT","icon_url":"javascript:x"},
                {"slug":"two","title":"Two Shops","downloads":50}],"total_hits":25}""");
        http.answers.put("https://hangar.papermc.io/api/v1/projects?limit=12&offset=0&platform=PAPER&query=a%20b"
                + "&sort=-downloads&version=26.3&category=economy", """
                {"result":[{"name":"TwoShops","namespace":{"owner":"o","slug":"TwoShops"},"stats":{"downloads":9}},
                {"name":"Three","namespace":{"owner":"o","slug":"Three"},"stats":{"downloads":7}}],"pagination":{"count":14}}""");
        JsonObject found = manager.search(" a b ", "economy", "downloads", false, 0);
        List<JsonElement> list = Json.list(found, "plugins");
        assertEquals("3", Json.text(found, "pages"));
        assertTrue(Json.flag(found, "more"));
        assertEquals(List.of("modrinth:two", "hangar:Three", "modrinth:alpha"),
                list.stream().map(plugin -> Json.text(plugin, "source")).toList());
        assertTrue(Json.flag(list.get(2), "installed"));
        assertNull(Json.at(list.get(2), "icon"));
        assertFalse(Json.flag(list.get(0), "installed"));
        assertEquals(0, Json.list(manager.search(null, null, null, false, 0), "plugins").size());
    }

    @Test
    void asksGithubLittleAndRemembersTheAnswer() throws Exception {
        String api = "https://api.github.com/repos/o/family";
        String releases = api + "/releases?per_page=20";
        String asset = "{\"name\":\"%s\",\"browser_download_url\":\"https://github.com/o/family/releases/download/2/%s\"}";
        http.answers.put(api, "{\"full_name\":\"o/family\",\"name\":\"family\",\"html_url\":\"https://github.com/o/family\"}");
        String release = "[{\"id\":1,\"tag_name\":\"2.0\",\"published_at\":\"" + java.time.Instant.now().minusSeconds(60)
                + "\",\"html_url\":\"https://github.com/o/family\",\"assets\":[%s]}]";
        http.answers.put(releases, release.formatted(""));
        manager.source("Alpha", "github:o/family");
        manager.source("Guess", "github:o/family");
        assertEquals(1, http.asked.get(api));
        assertEquals(1, http.asked.get(releases), "both plugins come from the same page");
        assertTrue(Json.flag(plugin("Alpha"), "update", "file_missing"));

        http.answers.put(releases, release.formatted(asset.formatted("Alpha-2.0.jar", "Alpha-2.0.jar") + ","
                + asset.formatted("Guess-2.0.jar", "Guess-2.0.jar")));
        manager.lookForLateFiles();
        assertTrue(Json.flag(plugin("Alpha"), "update", "installable"));
        assertTrue(Json.flag(plugin("Guess"), "update", "installable"));
        int before = http.asked.get(releases);
        manager.checkOnSchedule();
        assertEquals(before, http.asked.get(releases));

        http.refuses = true;
        GitHub again = new GitHub(http, null);
        assertThrows(IOException.class, () -> again.releases("o/family"));
        assertEquals("https://github.com/o/family/releases/download/2/Guess-2.0.jar", new Sites(http, "Paper",
                new GitHub(http, plugins.resolve("Pluginarr/github.json"))).load("github:o/family",
                InstalledPlugin.read(plugins.resolve("guess.jar"))).releases().get(0).url(), "kept over a restart");
        manager.check();
        assertEquals("2.0", Json.text(plugin("Alpha"), "update", "version"));
        assertTrue(Json.flag(plugin("Guess"), "confirmed"));
    }

    @Test
    void keepsWhatWasKnownWhenASiteRefuses() throws Exception {
        http.refuses = true;
        manager.check();
        assertEquals("1.1", Json.text(plugin("Alpha"), "update", "version"));
        assertEquals("refused", Json.text(plugin("Alpha"), "error"));
    }

    @Test
    void takesAGithubToken() throws Exception {
        assertThrows(Manager.Refused.class, () -> manager.githubToken("no spaces allowed here ok"));
        assertThrows(Manager.Refused.class, () -> manager.githubToken("github_pat_badbadbadbad"));
        String token = "github_pat_goodgoodgood";
        manager.githubToken(token);
        assertTrue(Json.flag(manager.overview(), "github", "has_token"));
        assertFalse(manager.overview().toString().contains(token));
        assertEquals(token, new Settings(plugins.resolve("Pluginarr/settings.json")).githubToken());
        manager.githubToken("");
        assertFalse(Json.flag(manager.overview(), "github", "has_token"));
        java.net.http.HttpHeaders used = java.net.http.HttpHeaders.of(Map.of("x-ratelimit-remaining", List.of("0"),
                "x-ratelimit-reset", List.of("1900000000")), (a, b) -> true);
        assertEquals(1900000000L, Http.reset(used).getEpochSecond());
        assertNull(Http.reset(java.net.http.HttpHeaders.of(Map.of("x-ratelimit-remaining", List.of("9"),
                "x-ratelimit-reset", List.of("1900000000")), (a, b) -> true)));
    }

    @Test
    void takesOnlyTheChosenChannels() throws Exception {
        String hash = InstalledPlugin.hash(folder.resolve("next.jar"), "SHA-512");
        modrinth("alpha", "MIT", release("r2", "1.1", "2026-02-01", "[\"26.3\"]", CDN, hash)
                .replace("\"release\"", "\"beta\""), release("r1", "1.0", "2026-01-01", "[\"26.3\"]", CDN, "00"));
        manager.policy("Alpha", "auto");
        manager.check();
        assertNull(Json.at(plugin("Alpha"), "update"));
        assertEquals("1.1", Json.text(plugin("Alpha"), "newest", "beta", "version"));
        assertThrows(Manager.Refused.class, () -> manager.channel("Alpha", "nightly", false));
        assertThrows(Manager.Refused.class, () -> manager.channel(null, "default", false));
        manager.channel(null, "beta", false);
        manager.channel("Alpha", "stable", false);
        assertNull(Json.at(plugin("Alpha"), "update"));
        manager.channel("Alpha", "default", false);
        assertEquals("1.1", Json.text(plugin("Alpha"), "update", "version"));
        manager.channel("Alpha", "stable", false);
        manager.channel(null, "alpha", true);
        assertFalse(Json.flag(plugin("Alpha"), "own_channel"));
        assertEquals("alpha", Json.text(plugin("Alpha"), "channel"));
        manager.channel(null, "stable", false);
        manager.channel("Alpha", "beta", false);
        assertEquals("1.1", Json.text(plugin("Alpha"), "update", "version"));
        assertEquals("beta", Json.text(plugin("Alpha"), "update", "channel"));
        manager.check();
        assertEquals("1.1", Json.text(plugin("Alpha"), "waiting"));
        assertEquals("stable", Json.text(plugin("Guess"), "channel"));
    }

    @Test
    void takesNoAlphaWhereOnlyBetasAreChosen() throws Exception {
        modrinth("alpha", "MIT", release("r2", "1.1", "2026-02-01", "[\"26.3\"]", CDN, "00").replace("\"release\"", "\"alpha\""));
        manager.channel("Alpha", "beta", false);
        manager.check();
        assertNull(Json.at(plugin("Alpha"), "update"));
        manager.channel("Alpha", "alpha", false);
        assertEquals("alpha", Json.text(plugin("Alpha"), "update", "channel"));
    }

    @Test
    void movesTheServerOnlyToChosenBuilds() throws Exception {
        http.answers.put("https://fill.papermc.io/v3/projects/paper/versions/26.4/builds/latest", "{\"id\":12,\"channel\":\"BETA\"}");
        manager.check();
        assertEquals("server_not_stable", Json.text(manager.upgrade("26.4", false), "verdict"));
        manager.serverChannel("beta");
        assertFalse("server_not_stable".equals(Json.text(manager.upgrade("26.4", false), "verdict")));
    }

    @Test
    void keepsTheBetasChosenBeforeChannels() throws Exception {
        Path old = folder.resolve("old.json");
        Files.writeString(old, "{\"everyone\":\"NOTIFY\",\"betas\":{\"A\":true,\"B\":false}}");
        Settings settings = new Settings(old);
        assertEquals(Channel.BETA, settings.channel("A"));
        assertEquals(Channel.STABLE, settings.channel("B"));
        assertNull(settings.channel("C"));
        settings.generalChannel(Channel.ALPHA, false);
        assertEquals(Channel.BETA, new Settings(old).channel("A"));
        assertFalse(Files.readString(old).contains("betas"));
    }

    @Test
    void followsAForkAndComesBack() throws Exception {
        http.answers.put("https://api.modrinth.com/v2/project/alpha", http.answers.get("https://api.modrinth.com/v2/project/alpha")
                .replace("\"source_url\":null", "\"source_url\":\"https://github.com/o/alpha\""));
        String api = "https://api.github.com/repos/";
        http.answers.put(api + "o/alpha/forks?sort=stargazers&per_page=100", """
                [{"full_name":"x/none","stargazers_count":0,"pushed_at":"2026-01-01T00:00:00Z"},
                {"full_name":"f/alpha","stargazers_count":3,"pushed_at":"2026-01-01T00:00:00Z"}]""");
        String url = "https://github.com/f/alpha/releases/download/v0.9/alpha.jar";
        http.answers.put(api + "f/alpha", "{\"full_name\":\"f/alpha\",\"name\":\"alpha\",\"html_url\":\"https://github.com/f/alpha\"}");
        http.answers.put(api + "x/none", "{\"full_name\":\"x/none\",\"name\":\"none\",\"html_url\":\"https://github.com/x/none\"}");
        http.answers.put(api + "f/alpha/releases?per_page=20", """
                [{"id":1,"tag_name":"v0.9","published_at":"2026-01-05T00:00:00Z","html_url":"https://github.com/f/alpha",
                "assets":[{"name":"alpha.jar","browser_download_url":"%s"}]}]""".formatted(url));
        http.files.put(url, jar(folder.resolve("fork.jar"), "Alpha", "0.9", ""));
        manager.check();
        List<JsonElement> forks = Json.list(manager.forks("Alpha"), "forks");
        assertEquals(List.of("github:f/alpha", "github:x/none"), forks.stream().map(fork -> Json.text(fork, "source")).toList());
        assertEquals("v0.9", Json.text(forks.get(0), "version"));
        assertThrows(Manager.Refused.class, () -> manager.follow("Alpha", "github:x/none"));
        assertThrows(Manager.Refused.class, () -> manager.follow("Alpha", "https://modrinth.com/plugin/alpha"));
        assertThrows(Manager.Refused.class, () -> manager.follow("Guess", "github:f/alpha"));

        manager.follow("Alpha", "https://github.com/f/alpha");
        assertEquals("modrinth:alpha", Json.text(plugin("Alpha"), "fork_of"));
        assertEquals("v0.9", Json.text(plugin("Alpha"), "update", "version"), "even though its number is lower");
        assertNull(Json.text(Json.list(manager.update(List.of("Alpha"))).get(0), "problem"));
        assertEquals("0.9", Json.text(plugin("Alpha"), "waiting"));
        Files.move(updates.resolve("alpha-1.0.jar"), plugins.resolve("alpha-1.0.jar"),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        manager.check();
        assertEquals("0.9", Json.text(plugin("Alpha"), "version"));
        assertNull(Json.at(plugin("Alpha"), "update"));

        manager.follow("Alpha", "");
        assertNull(Json.text(plugin("Alpha"), "fork_of"));
        assertEquals("modrinth:alpha", Json.text(plugin("Alpha"), "source"));
        assertEquals("1.1", Json.text(plugin("Alpha"), "update", "version"));
    }

    @Test
    void choosesWhatTheNextStartInstalls() throws Exception {
        Path file = folder.resolve("pluginarr-server.env");
        assertEquals("latest", Json.text(manager.overview(), "server", "next", "minecraft"));
        assertEquals("LATEST", Json.text(manager.overview(), "server", "image_version"));
        http.answers.put("https://fill.papermc.io/v3/projects/paper/versions/26.3/builds/277", "{}");
        assertTrue(Json.flag(manager.chooseServer("26.3", 277), "changes"));
        assertEquals("26.3", Json.text(manager.overview(), "server", "image_version"));
        assertEquals(List.of("VERSION=26.3", "PAPER_BUILD=277", "PAPERBUILD="),
                Files.readAllLines(file).stream().filter(line -> !line.startsWith("#")).toList());
        assertFalse(Json.flag(manager.chooseServer("26.3", null), "changes"));
        assertTrue(Json.flag(manager.chooseServer("26.4", null), "changes"));
        String kept = Files.readString(file);
        for (String bad : new String[] {"26.2", "1.21.4", "27.1", "26.4; rm x", "$(x)", "", null}) {
            assertThrows(Manager.Refused.class, () -> manager.chooseServer(bad, null), bad);
        }
        assertThrows(Manager.Refused.class, () -> manager.chooseServer("26.3", 9999));
        assertThrows(Manager.Refused.class, () -> manager.chooseServer("latest", 5));
        assertEquals(kept, Files.readString(file));
        manager.chooseServer("latest", null);
        assertTrue(Files.readString(file).contains("VERSION=LATEST\n"));
    }

    @Test
    void leavesOtherContainersAlone() throws Exception {
        assertNull(VersionFile.of(Map.of(), "LATEST"));
        assertNull(VersionFile.of(Map.of("LOAD_ENV_FROM_FILE", "/data/mine.env", "TYPE", "PAPER"), "LATEST"));
        String path = folder + "/x/pluginarr-server.env";
        assertNull(VersionFile.of(Map.of("LOAD_ENV_FROM_FILE", path, "TYPE", "FABRIC"), "LATEST"));
        assertNull(VersionFile.of(Map.of("LOAD_ENV_FROM_FILE", path, "TYPE", "PAPER", "PAPER_CUSTOM_JAR", "/a.jar"), "26.3"));
        assertNull(VersionFile.of(Map.of("LOAD_ENV_FROM_FILE", path, "TYPE", "PAPER"), null));
        VersionFile file = VersionFile.of(Map.of("LOAD_ENV_FROM_FILE", path, "DECLARED_TYPE", "PAPER", "PAPER_BUILD", "5"), "26.3");
        file.ensure();
        assertEquals(new VersionFile.Choice("26.3", 5), file.read());
    }

    @Test
    void announcementsBecomePlainText() {
        assertEquals("Hi & bye\n- one\n- two", Sites.plain("<b>Hi</b> &amp;\n bye<ul><li>one</li><li>two</li></ul>"));
    }

    private String hidden(String tag, String jarName, String version) throws IOException {
        String api = "https://api.github.com/repos/o/secret";
        String asset = api + "/releases/assets/" + version.replace(".", "");
        Path file = folder.resolve("secret.jar");
        http.files.put(asset, jar(file, jarName, version, ""));
        http.answers.put(api, "{\"full_name\":\"o/secret\",\"name\":\"secret\",\"private\":true,"
                + "\"html_url\":\"https://github.com/o/secret\",\"license\":{\"spdx_id\":\"MIT\"}}");
        http.answers.put(api + "/releases?per_page=20", """
                [{"id":"%s","tag_name":"%s","published_at":"2026-03-01T00:00:00Z","html_url":"https://github.com/o/secret",
                "assets":[{"name":"secret.jar","url":"%s","digest":"sha256:%s","browser_download_url":"https://github.com/o/secret/x.jar"}]}]"""
                .formatted(version, tag, asset, InstalledPlugin.hash(file, "SHA-256")));
        return asset;
    }

    @Test
    void followsAPrivateRepository() throws Exception {
        assertTrue(assertThrows(Manager.Refused.class, () -> manager.install("https://github.com/o/secret")).getMessage()
                .contains("add a token"));
        String first = hidden("v1.0", "Fresh", "1.0");
        manager.githubToken("github_pat_goodgoodgood");
        assertTrue(Json.flag(manager.install("https://github.com/o/secret"), "installed"), "the 404 from before the token is forgotten");
        assertEquals(List.of(first), http.fetched);
        JsonElement fresh = plugin("Fresh");
        assertEquals("github:o/secret", Json.text(fresh, "source"));
        assertEquals("closed", Json.text(fresh, "open_source"));
        assertTrue(Json.flag(fresh, "private_repository"));
        assertNull(Json.text(fresh, "code"));

        manager.policy("Fresh", "auto");
        String second = hidden("v1.1", "Fresh", "1.1");
        Thread.sleep(5);
        // Asks GitHub again now. The check alone keeps answers of the last minute.
        manager.install("github:o/secret");
        http.fetched.clear();
        manager.check();
        assertEquals(List.of(second), http.fetched);
        assertEquals("1.1", Json.text(plugin("Fresh"), "waiting"));
    }

    @Test
    void followsARepositoryForAPluginPutInByHand() throws Exception {
        hidden("v2.0", "Own Plugin", "2.0");
        assertTrue(Json.flag(manager.install("https://github.com/o/secret"), "followed"));
        assertEquals("v2.0", Json.text(plugin("Own Plugin"), "update", "version"));
        hidden("v2.0", "Alpha", "2.0");
        assertTrue(Json.text(manager.install("https://github.com/o/secret"), "problem").contains("already installed"));
        assertEquals("modrinth:alpha", Json.text(plugin("Alpha"), "source"));
        http.answers.put("https://api.github.com/repos/o/secret/releases?per_page=20", "[]");
        Thread.sleep(5);
        assertTrue(assertThrows(Manager.Refused.class, () -> manager.install("github:o/secret")).getMessage().contains("no release"));
        http.answers.remove("https://api.github.com/repos/o/secret/releases?per_page=20");
        Thread.sleep(5);
        assertEquals(Http.NOT_ALLOWED, assertThrows(IOException.class, () -> manager.install("github:o/secret")).getMessage());
    }

    @Test
    void downloadsOnlyFromKnownAddresses() {
        assertTrue(Http.downloadable("https://api.github.com/repos/o/r/releases/assets/12"));
        assertFalse(Http.downloadable("https://api.github.com/repos/o/r/releases/assets/12/../../x"));
        assertFalse(Http.downloadable("https://api.github.com/user"));
        assertFalse(Http.downloadable("https://api.github.com.example.com/repos/o/r/releases/assets/12"));
        assertFalse(Http.downloadable(null));
    }

    private JsonObject upload(String name, String version, String extra) throws Exception {
        return manager.upload(new java.io.ByteArrayInputStream(jar(folder.resolve("given.jar"), name, version, extra)));
    }

    @Test
    void takesAnUploadedFile() throws Exception {
        assertTrue(Json.flag(upload("Fresh", "1.0", ""), "taken"));
        assertEquals("new", Json.text(plugin("Fresh"), "state"));
        assertEquals("1.0", Json.text(upload("Alpha", "3.0", ""), "replaces"));
        assertEquals("3.0", Json.text(plugin("Alpha"), "waiting"));
        assertEquals("1.0", InstalledPlugin.read(plugins.resolve("alpha-1.0.jar")).version(), "only at the restart");
        manager.policy("Alpha", "auto");
        assertTrue(Json.flag(upload("Alpha", "0.5", ""), "taken"));
        assertEquals("notify", Json.text(plugin("Alpha"), "policy"), "an older one is not updated away again");
        assertTrue(Json.flag(manager.upload(Files.newInputStream(plugins.resolve("alpha-1.0.jar"))), "same"));
        assertNull(Json.text(plugin("Alpha"), "waiting"));
        assertEquals(List.of("Vault"), Json.strings(upload("Needy", "1", "depend: [Vault]\n"), "missing"));
        assertTrue(Json.text(upload("Later", "1", "api-version: '26.4'\n"), "problem").contains("26.4"));
        assertFalse(Json.flag(upload("../evil", "1", ""), "taken"));
        for (byte[] bad : List.of(new byte[0], "not a jar".getBytes(StandardCharsets.UTF_8))) {
            assertThrows(Manager.Refused.class, () -> manager.upload(new java.io.ByteArrayInputStream(bad)));
        }
        try (var files = Files.list(updates)) {
            assertEquals(0, files.count(), "nothing is left behind");
        }
    }

    // Through HTTP

    private final HttpClient client = HttpClient.newHttpClient();
    private String address;

    private HttpResponse<String> send(String path, String body, String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(address + path));
        if (headers.length > 0) {
            request.headers(headers);
        }
        return client.send(body == null ? request.build()
                : request.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private WebServer web() throws IOException {
        WebServer web = new WebServer(new InetSocketAddress("127.0.0.1", 0), "",
                List.of("https://claude.ai/api/mcp/auth_callback"), manager, auth,
                new Attempts(java.time.Clock.systemUTC()), new Mcp(manager, "test"),
                Logger.getAnonymousLogger());
        address = "http://127.0.0.1:" + web.port();
        return web;
    }

    @Test
    void thePageNeedsThePassword() throws Exception {
        WebServer web = web();
        try {
            for (String path : List.of("/", "/app.js", "/style.css", "/icon.svg")) {
                assertEquals(200, send(path, null).statusCode());
            }
            assertEquals(404, send("/../plugin.yml", null).statusCode());
            assertEquals(401, send("/api/overview", null).statusCode());
            assertEquals(401, send("/api/login", "{}", "X-Pluginarr", "1").statusCode());
            String password = auth.newPassword();
            assertEquals(403, send("/api/login", "{\"password\":\"" + password + "\"}").statusCode());
            HttpResponse<String> login = send("/api/login", "{\"password\":\"" + password + "\"}", "X-Pluginarr", "1");
            assertEquals(200, login.statusCode());
            String cookie = login.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
            assertEquals(200, send("/api/overview", null, "Cookie", cookie).statusCode());
            assertEquals(401, send("/api/update", "{\"all\":true}", "X-Pluginarr", "1").statusCode());
            assertEquals(400, send("/api/restart", "{}", "X-Pluginarr", "1", "Cookie", cookie).statusCode());
            byte[] file = jar(folder.resolve("sent.jar"), "Fresh", "1.0", "");
            for (String signedIn : List.of("no=1", cookie)) {
                HttpResponse<String> sent = client.send(HttpRequest.newBuilder(URI.create(address + "/api/upload"))
                        .headers("X-Pluginarr", "1", "Cookie", signedIn).POST(HttpRequest.BodyPublishers.ofByteArray(file)).build(),
                        HttpResponse.BodyHandlers.ofString());
                assertEquals(signedIn.equals(cookie) ? 200 : 401, sent.statusCode());
                assertEquals(signedIn.equals(cookie), Files.exists(plugins.resolve("Fresh-1.0.jar")));
            }
            assertEquals(403, send("/api/upload", "x", "Cookie", cookie).statusCode());
            assertFalse(Files.readString(plugins.resolve("Pluginarr/auth.json")).contains(password));
            auth.newPassword();
            assertEquals(401, send("/api/overview", null, "Cookie", cookie).statusCode());
        } finally {
            web.stop();
        }
    }

    @Test
    void thePasswordCanBeChosen() throws Exception {
        WebServer web = web();
        try {
            String old = auth.newPassword();
            String cookie = send("/api/login", "{\"password\":\"" + old + "\"}", "X-Pluginarr", "1").headers()
                    .firstValue("Set-Cookie").orElseThrow().split(";")[0];
            String key = auth.issue(Auth.Kind.KEY, "key", null);
            String[] signedIn = {"X-Pluginarr", "1", "Cookie", cookie};
            String chosen = "pão com çhouriço";
            assertEquals(401, send("/api/password", "{}", "X-Pluginarr", "1").statusCode());
            assertTrue(send("/api/password", "{\"current\":\"" + old + "\",\"password\":\"short\"}", signedIn).body()
                    .contains("password_length"));
            assertTrue(send("/api/password", "{\"current\":\"no\",\"password\":\"" + chosen + "\"}", signedIn).body()
                    .contains("wrong_current"));
            HttpResponse<String> changed = send("/api/password",
                    "{\"current\":\"" + old + "\",\"password\":\"" + chosen + "\"}", signedIn);
            assertEquals(200, changed.statusCode());
            String fresh = changed.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
            assertEquals(200, send("/api/overview", null, "Cookie", fresh).statusCode());
            assertEquals(401, send("/api/overview", null, "Cookie", cookie).statusCode());
            assertFalse(auth.valid(key, Auth.Kind.KEY));
            assertFalse(auth.checkPassword(old));
            assertTrue(new Auth(plugins.resolve("Pluginarr/auth.json"))
                    .checkPassword(java.text.Normalizer.normalize(chosen, java.text.Normalizer.Form.NFD)));
        } finally {
            web.stop();
        }
    }

    @Test
    void wrongPasswordsAreLimited() throws Exception {
        WebServer web = web();
        try {
            String right = "{\"password\":\"" + auth.newPassword() + "\"}";
            for (int i = 0; i < Attempts.EACH; i++) {
                assertEquals(401, send("/api/login", "{\"password\":\"no\"}", "X-Pluginarr", "1",
                        "CF-Connecting-IP", "203.0.113.9").statusCode());
            }
            assertEquals(429, send("/api/login", right, "X-Pluginarr", "1", "CF-Connecting-IP", "203.0.113.9").statusCode());
            assertEquals(200, send("/api/login", right, "X-Pluginarr", "1", "CF-Connecting-IP", "203.0.113.10").statusCode());
        } finally {
            web.stop();
        }
        Attempts attempts = new Attempts(java.time.Clock.systemUTC());
        for (int i = 0; i < Attempts.ALL; i++) {
            assertTrue(attempts.start("address " + i));
        }
        assertFalse(attempts.start("one more"));
        attempts.reset();
        assertTrue(attempts.start("one more"));
    }

    /** Version 1.0 stored generated passwords another way, and an update must not lock anyone out. */
    @Test
    void passwordsFromVersionOneStillWork() throws Exception {
        Path file = folder.resolve("auth.json");
        String sha256 = "5e884898da28047151d0e56f8dc6292773603d0d6aabbdd62a11ef721d1542d8";
        Files.writeString(file, "{\"password\":\"" + sha256 + "\",\"tokens\":{}}");
        assertTrue(new Auth(file).checkPassword("password"));
        assertFalse(new Auth(file).checkPassword(sha256));
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    @Test
    void anMcpClientSignsInAndUsesTheTools() throws Exception {
        WebServer web = web();
        try {
            String password = auth.newPassword();
            HttpResponse<String> refused = send("/mcp", "{}");
            assertEquals(401, refused.statusCode());
            assertTrue(refused.headers().firstValue("WWW-Authenticate").orElseThrow().contains("resource_metadata"));
            JsonElement resource = JsonParser.parseString(send("/.well-known/oauth-protected-resource/mcp", null).body());
            assertEquals(address + "/mcp", Json.text(resource, "resource"));
            assertEquals(400, send("/oauth/register", "{\"redirect_uris\":[\"https://evil.example/\"]}").statusCode());

            String redirect = "https://claude.ai/api/mcp/auth_callback";
            String client = Json.text(JsonParser.parseString(
                    send("/oauth/register", "{\"redirect_uris\":[\"" + redirect + "\"]}").body()), "client_id");
            String verifier = "v".repeat(43);
            String query = "client_id=" + client + "&redirect_uri=" + encode(redirect) + "&response_type=code&state=s%26t"
                    + "&code_challenge_method=S256&code_challenge=" + Auth.challenge(verifier);
            assertEquals(200, send("/oauth/authorize?" + query, null).statusCode());
            assertEquals(400, send("/oauth/authorize?" + query.replace("claude.ai", "evil.example"), null).statusCode());
            assertEquals(401, send("/oauth/authorize", query + "&password=wrong").statusCode());
            String location = send("/oauth/authorize", query + "&password=" + password).headers()
                    .firstValue("Location").orElseThrow();
            assertTrue(location.startsWith(redirect + "?code=") && location.endsWith("&state=s%26t"));
            String code = location.replaceAll(".*[?&]code=([^&]+).*", "$1");
            String exchange = "grant_type=authorization_code&client_id=" + client + "&redirect_uri=" + encode(redirect)
                    + "&code=" + code + "&code_verifier=" + verifier;
            JsonElement tokens = JsonParser.parseString(send("/oauth/token", exchange).body());
            assertEquals(400, send("/oauth/token", exchange).statusCode(), "a code works once");
            String refresh = "grant_type=refresh_token&client_id=" + client + "&refresh_token="
                    + Json.text(tokens, "refresh_token");
            assertEquals(200, send("/oauth/token", refresh).statusCode());
            assertEquals(200, send("/oauth/token", refresh).statusCode(), "the answer to the first may have been lost");
            assertEquals(400, send("/oauth/token", refresh.replace("client_id=" + client, "client_id=other")).statusCode());
            assertTrue(send("/oauth/authorize?" + query, null, "Accept-Language", "pt-PT,pt;q=0.9").body().contains("Ligar ao Pluginarr"));

            String bearer = "Bearer " + Json.text(tokens, "access_token");
            JsonElement hello = JsonParser.parseString(send("/mcp", """
                    {"jsonrpc":"2.0","id":0,"method":"initialize","params":{"protocolVersion":"2025-11-25"}}""",
                    "Authorization", bearer).body());
            assertEquals("2025-11-25", Json.text(hello, "result", "protocolVersion"));
            assertEquals(202, send("/mcp", "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}",
                    "Authorization", bearer).statusCode());

            String modern = """
                    {"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"update_plugins","arguments":{"names":["Alpha"]},
                    "_meta":{"io.modelcontextprotocol/protocolVersion":"2026-07-28","io.modelcontextprotocol/clientCapabilities":{}}}}""";
            assertEquals(400, send("/mcp", modern, "Authorization", bearer).statusCode(), "headers are required");
            JsonElement updated = JsonParser.parseString(send("/mcp", modern, "Authorization", bearer,
                    "MCP-Protocol-Version", "2026-07-28", "Mcp-Method", "tools/call", "Mcp-Name", "update_plugins").body());
            assertEquals("complete", Json.text(updated, "result", "resultType"));
            assertFalse(Json.flag(updated, "result", "isError"));
            assertEquals("1.1", Json.text(plugin("Alpha"), "waiting"));
            assertEquals(403, send("/mcp", modern, "Authorization", bearer, "Origin", "https://evil.example").statusCode());
            assertNotNull(auth.issue(Auth.Kind.KEY, "key", null));
        } finally {
            web.stop();
        }
    }
}
