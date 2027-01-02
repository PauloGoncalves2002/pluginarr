package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads plugin pages from Modrinth, Hangar, GitHub and SpigotMC (through Spiget). */
class Sites {
    private static final String MODRINTH = "https://api.modrinth.com/v2";
    private static final String HANGAR = "https://hangar.papermc.io/api/v1";
    private static final String SPIGET = "https://api.spiget.org/v2/resources/";

    static final Pattern SOURCE = Pattern.compile(
            "(modrinth|hangar):[A-Za-z0-9_.!@$()`+,\"\\-']{1,80}|github:[A-Za-z0-9-]{1,40}/[A-Za-z0-9_.-]{1,100}|spigot:\\d{1,9}");
    private static final Pattern GITHUB_URL =
            Pattern.compile("https?://(?:www\\.)?github\\.com/([A-Za-z0-9-]+)/([A-Za-z0-9_.-]+?)(?:\\.git)?(?:[/#?].*)?");
    private static final List<Map.Entry<String, Pattern>> PAGES = List.of(
            Map.entry("modrinth:", Pattern.compile("https?://modrinth\\.com/(?:plugin|mod|project)/([A-Za-z0-9_-]+).*")),
            Map.entry("hangar:", Pattern.compile("https?://hangar\\.papermc\\.io/[^/]+/([A-Za-z0-9_-]+).*")),
            Map.entry("spigot:", Pattern.compile("https?://(?:www\\.)?spigotmc\\.org/resources/(?:[^/]*\\.)?(\\d+).*")));
    private static final Pattern OTHER_PLATFORM =
            Pattern.compile("(?i).*(sources|javadoc|[-_.]api[-_.]|fabric|forge|velocity|bungee|sponge|waterfall|quilt).*");
    private static final Pattern THIS_PLATFORM = Pattern.compile("(?i).*(paper|bukkit|spigot).*");

    private static final int MOST_FORKS = 8;

    private final Http http;
    /** The Modrinth names for the kinds of plugin this server can load. */
    private final String loaders;
    private final GitHub github;

    Sites(Http http, String software) {
        this(http, software, new GitHub(http, null));
    }

    Sites(Http http, String software, GitHub github) {
        this.http = http;
        this.github = github;
        this.loaders = Http.encode(Json.array(loaders(software)).toString());
    }

    GitHub github() {
        return github;
    }

    static List<String> loaders(String software) {
        return switch (software.toLowerCase(Locale.ROOT)) {
            case "folia" -> List.of("folia");
            case "purpur" -> List.of("paper", "spigot", "bukkit", "purpur");
            default -> List.of("paper", "spigot", "bukkit");
        };
    }

    /** Turns a page address, such as a plugin's website, into a source. Null when it is not one of the sites. */
    static String sourceOf(String url) {
        if (url == null) {
            return null;
        }
        String address = url.trim();
        for (Map.Entry<String, Pattern> page : PAGES) {
            Matcher matcher = page.getValue().matcher(address);
            if (matcher.matches()) {
                return page.getKey() + matcher.group(1);
            }
        }
        String repository = repository(address);
        return repository == null ? null : "github:" + repository;
    }

    private static String repository(String url) {
        Matcher matcher = GITHUB_URL.matcher(url == null ? "" : url.trim());
        return matcher.matches() ? matcher.group(1) + "/" + matcher.group(2) : null;
    }

    /** A file recognised by its hash: where it was published, and which release it is. */
    record Match(String source, String release) {
    }

    /** Looks up many jars at once on Modrinth. The result is keyed by SHA-1. */
    Map<String, Match> modrinthByHash(Collection<String> sha1) throws IOException {
        Map<String, Match> matches = new HashMap<>();
        if (sha1.isEmpty()) {
            return matches;
        }
        JsonElement found = http.post(MODRINTH + "/version_files",
                Json.object("hashes", Json.array(sha1), "algorithm", "sha1").toString());
        if (found instanceof JsonObject versions) {
            versions.entrySet().forEach(entry -> matches.put(entry.getKey(), new Match(
                    "modrinth:" + Json.text(entry.getValue(), "project_id"), Json.text(entry.getValue(), "id"))));
        }
        return matches;
    }

    String hangarByHash(String sha256) throws IOException {
        String slug = Json.text(http.get(HANGAR + "/versions/hash/" + sha256), "namespace", "slug");
        return slug == null ? null : "hangar:" + slug;
    }

    Listing load(String source) throws IOException {
        return load(source, null);
    }

    /**
     * Returns null when the page does not exist.
     *
     * @param plugin tells which file is meant where a release has several, or null
     */
    Listing load(String source, InstalledPlugin plugin) throws IOException {
        if (!SOURCE.matcher(source).matches()) {
            throw new IOException("Unknown kind of source: " + source);
        }
        String id = source.substring(source.indexOf(':') + 1);
        Listing listing = switch (source.substring(0, source.indexOf(':'))) {
            case "modrinth" -> modrinth(id);
            case "hangar" -> hangar(id);
            case "github" -> github(id, plugin);
            default -> spigot(id);
        };
        return listing == null ? null : withRepositoryLicense(listing);
    }

    private Listing modrinth(String id) throws IOException {
        JsonElement project = http.get(MODRINTH + "/project/" + Http.encode(id));
        if (project == null) {
            return null;
        }
        String slug = Json.text(project, "slug");
        String page = "https://modrinth.com/plugin/" + slug;
        JsonElement versions = http.get(MODRINTH + "/project/" + Http.encode(id)
                + "/version?include_changelog=false&loaders=" + loaders);
        List<Release> releases = new ArrayList<>();
        for (JsonElement version : Json.list(versions)) {
            List<JsonElement> files = Json.list(version, "files");
            JsonElement file = files.stream().filter(f -> Json.flag(f, "primary")).findFirst()
                    .orElse(files.isEmpty() ? null : files.get(0));
            String number = Json.text(version, "version_number");
            releases.add(new Release(Json.text(version, "id"), number,
                    Channel.of(Json.text(version, "version_type")), Json.time(version, "date_published"),
                    Json.strings(version, "game_versions"), Json.text(file, "url"), "SHA-512",
                    Json.text(file, "hashes", "sha512"), page + "/version/" + Json.text(version, "id"), null));
        }
        return new Listing("modrinth:" + slug, Json.text(project, "title"), page, Json.text(project, "license", "id"),
                Json.text(project, "license", "name"), Json.text(project, "source_url"), releases, null);
    }

    private Listing hangar(String slug) throws IOException {
        JsonElement project = http.get(HANGAR + "/projects/" + Http.encode(slug));
        if (project == null) {
            return null;
        }
        String page = "https://hangar.papermc.io/" + Json.text(project, "namespace", "owner") + "/"
                + Json.text(project, "namespace", "slug");
        JsonElement versions = http.get(HANGAR + "/projects/" + Http.encode(slug)
                + "/versions?limit=25&offset=0&platform=PAPER");
        List<Release> releases = new ArrayList<>();
        for (JsonElement version : Json.list(versions, "result")) {
            JsonElement download = Json.at(version, "downloads", "PAPER");
            String name = Json.text(version, "name");
            String channel = String.valueOf(Json.text(version, "channel", "name"));
            Channel level = Channel.of(channel + " " + name, Json.strings(version, "channel", "flags").contains("UNSTABLE"));
            releases.add(new Release(Json.text(version, "id"), name, level, Json.time(version, "createdAt"),
                    Json.strings(version, "platformDependencies", "PAPER"), Json.text(download, "downloadUrl"),
                    "SHA-256", Json.text(download, "fileInfo", "sha256Hash"), page + "/versions/" + Http.encode(name),
                    given(Json.text(version, "description"))));
        }
        String code = null;
        for (JsonElement section : Json.list(project, "settings", "links")) {
            for (JsonElement link : Json.list(section, "links")) {
                String url = Json.text(link, "url");
                String name = String.valueOf(Json.text(link, "name")).toLowerCase(Locale.ROOT);
                if (code == null && (repository(url) != null || name.contains("source")) && !name.contains("issue")) {
                    code = repository(url) == null ? url : "https://github.com/" + repository(url);
                }
            }
        }
        String license = Json.text(project, "settings", "license", "type");
        String licenseName = Json.text(project, "settings", "license", "name");
        return new Listing("hangar:" + Json.text(project, "namespace", "slug"), Json.text(project, "name"), page,
                license, licenseName == null ? license : licenseName, code, releases, null);
    }

    /** The GitHub repository a plugin's code is in, as "owner/name", or null. */
    static String codeOf(Listing listing) {
        return listing.source().startsWith("github:") ? listing.source().substring(7) : repository(listing.code());
    }

    /**
     * The best-known forks of a repository. Those looked at first also say whether they have a jar to install,
     * which takes one request each.
     */
    JsonArray forks(String repository, InstalledPlugin plugin) throws IOException {
        List<JsonElement> found = new ArrayList<>(github.forks(repository));
        found.removeIf(fork -> Json.flag(fork, "archived") && "0".equals(Json.text(fork, "stargazers_count")));
        // Sorting is stable, so the most stars come first and, among equals, the latest changes.
        found.sort(Comparator.comparing((JsonElement fork) -> String.valueOf(Json.text(fork, "pushed_at"))).reversed());
        found.sort(Comparator.comparingInt((JsonElement fork) ->
                Integer.parseInt(Json.text(fork, "stargazers_count"))).reversed());
        JsonArray forks = new JsonArray();
        for (JsonElement fork : found.stream().limit(MOST_FORKS).toList()) {
            String name = Json.text(fork, "full_name");
            Release newest = releases(name, plugin, false).stream().filter(release -> release.url() != null)
                    .max(Comparator.comparing(Release::published)).orElse(null);
            forks.add(Json.object("source", "github:" + name, "page", Json.text(fork, "html_url"),
                    "description", Json.text(fork, "description"), "stars", Json.at(fork, "stargazers_count"),
                    "changed", Json.time(fork, "pushed_at"), "version", newest == null ? null : newest.version(),
                    "published", newest == null ? null : newest.published(),
                    "channel", newest == null ? null : newest.channel().key()));
        }
        return forks;
    }

    private Listing github(String repository, InstalledPlugin plugin) throws IOException {
        JsonElement repo = github.repository(repository);
        if (repo == null) {
            return null;
        }
        if (Json.flag(repo, "private")) {
            // Whatever its licence says, nobody else can read the code.
            return new Listing("github:" + Json.text(repo, "full_name"), Json.text(repo, "name"), Json.text(repo, "html_url"),
                    "ARR", "Private repository", null, releases(repository, plugin, true), null, true);
        }
        String license = Json.text(repo, "license", "spdx_id");
        return new Listing("github:" + Json.text(repo, "full_name"), Json.text(repo, "name"),
                Json.text(repo, "html_url"), license, Json.text(repo, "license", "name"), Json.text(repo, "html_url"),
                releases(repository, plugin, false), null);
    }

    private List<Release> releases(String repository, InstalledPlugin plugin, boolean hidden) throws IOException {
        List<Release> releases = new ArrayList<>();
        List<JsonElement> published = github.releases(repository);
        if (published == null && hidden) {
            throw new IOException(Http.NOT_ALLOWED);
        }
        for (JsonElement release : published == null ? List.<JsonElement>of() : published) {
            if (Json.flag(release, "draft")) {
                continue;
            }
            JsonElement jar = jar(Json.list(release, "assets"), plugin);
            String digest = Json.text(jar, "digest");
            String tag = Json.text(release, "tag_name");
            releases.add(new Release(Json.text(release, "id"), tag,
                    Channel.of(tag, Json.flag(release, "prerelease")), Json.time(release, "published_at"),
                    List.of(), Json.text(jar, hidden ? "url" : "browser_download_url"), "SHA-256",
                    digest != null && digest.startsWith("sha256:") ? digest.substring(7) : null,
                    Json.text(release, "html_url"), given(Json.text(release, "body"))));
        }
        return releases;
    }

    /** The one jar for this kind of server, or null when it is not clear which one that is. */
    static JsonElement jar(List<JsonElement> assets, InstalledPlugin plugin) {
        List<JsonElement> jars = assets.stream().filter(asset -> {
            String name = String.valueOf(Json.text(asset, "name"));
            return name.endsWith(".jar") && !OTHER_PLATFORM.matcher(name).matches();
        }).toList();
        // Some projects publish a family of plugins together, such as EssentialsX. The installed file tells which one it is.
        for (String own : plugin == null ? List.<String>of() : List.of(plugin.file().getFileName().toString(), plugin.name())) {
            List<JsonElement> same = jars.stream().filter(asset -> stem(Json.text(asset, "name")).equals(stem(own))).toList();
            if (same.size() == 1) {
                return same.get(0);
            }
        }
        if (jars.size() > 1) {
            jars = jars.stream().filter(asset -> THIS_PLATFORM.matcher(Json.text(asset, "name")).matches()).toList();
        }
        return jars.size() == 1 ? jars.get(0) : null;
    }

    /** A file's name without its version: "EssentialsXChat-2.22.1.jar" gives "essentialsxchat". */
    private static String stem(String file) {
        return file.toLowerCase(Locale.ROOT).replaceAll("\\.jar$", "").replaceAll("[-_. ]v?\\d.*$", "").replaceAll("[^a-z0-9]", "");
    }

    private Listing spigot(String id) throws IOException {
        JsonElement resource = http.get(SPIGET + id);
        if (resource == null) {
            return null;
        }
        String page = "https://www.spigotmc.org/resources/" + id + "/";
        JsonElement latest = http.get(SPIGET + id + "/versions/latest");
        List<Release> releases = new ArrayList<>();
        if (latest != null) {
            String version = Json.text(latest, "name");
            String seconds = Json.text(latest, "releaseDate");
            // SpigotMC publishes no file hashes, so there is no download address: the page is opened by hand.
            releases.add(new Release(Json.text(latest, "id"), version, Channel.of(version),
                    seconds == null ? Instant.EPOCH : Instant.ofEpochSecond(Long.parseLong(seconds)),
                    Json.strings(resource, "testedVersions"), null, null, null, page, null));
        }
        String code = Json.text(resource, "sourceCodeLink");
        return new Listing("spigot:" + id, Json.text(resource, "name"), page, null, null,
                code != null && code.startsWith("http") ? code : null, releases, null);
    }

    private static String given(String notes) {
        return notes == null ? "" : notes;
    }

    /** Adds what changed in each version, for the sites that do not say so in their list of versions. */
    List<Release> withNotes(Listing listing, List<Release> releases) throws IOException {
        List<String> ids = releases.stream().filter(release -> release.notes() == null).map(Release::id).toList();
        if (ids.isEmpty()) {
            return releases;
        }
        Map<String, String> notes = new HashMap<>();
        if (listing.source().startsWith("modrinth:")) {
            JsonElement versions = http.get(MODRINTH + "/versions?ids=" + Http.encode(Json.array(ids).toString())
                    + "&include_changelog=true");
            for (JsonElement version : Json.list(versions)) {
                notes.put(Json.text(version, "id"), given(Json.text(version, "changelog")));
            }
        } else if (listing.source().startsWith("spigot:")) {
            // Only the latest version is known there, and only the latest announcement goes with it.
            JsonElement latest = http.get(SPIGET + listing.source().substring(7) + "/updates/latest");
            String html = Json.text(latest, "description");
            if (html != null) {
                notes.put(ids.get(0), "**" + given(Json.text(latest, "title")) + "**\n\n"
                        + plain(new String(Base64.getMimeDecoder().decode(html), StandardCharsets.UTF_8)));
            }
        }
        return releases.stream().map(release -> release.notes() != null ? release
                : release.withNotes(given(notes.get(release.id())))).toList();
    }

    static String plain(String html) {
        return html.replaceAll("\\s+", " ").replaceAll("(?i)<li[^>]*>", "\n- ").replaceAll("(?i)<br ?/?>|</(p|div|ul|ol|h\\d)>", "\n")
                .replaceAll("<[^>]*>", "").replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&#039;", "'").replace("&amp;", "&")
                .replaceAll(" *\n *", "\n").replaceAll("\n{3,}", "\n\n").trim();
    }

    /** Many pages leave the licence out, or give only its text. The repository usually says which one it is. */
    private Listing withRepositoryLicense(Listing listing) {
        String repository = repository(listing.code());
        if (repository == null || Openness.of(listing) == Openness.OPEN || listing.source().startsWith("github:")) {
            return listing;
        }
        String license;
        try {
            license = Json.text(github.license(repository), "license", "spdx_id");
        } catch (IOException limited) {
            return listing;
        }
        return Openness.of(license, null) == Openness.OPEN ? listing.withLicense(license, license) : listing;
    }
}
