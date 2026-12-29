package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads plugin pages from Modrinth, Hangar, GitHub and SpigotMC (through Spiget). */
class Sites {
    private static final String MODRINTH = "https://api.modrinth.com/v2";
    private static final String HANGAR = "https://hangar.papermc.io/api/v1";
    private static final String GITHUB = "https://api.github.com/repos/";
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

    private final Http http;
    /** The Modrinth names for the kinds of plugin this server can load. */
    private final String loaders;
    private final Map<String, String> githubLicenses = new ConcurrentHashMap<>();

    Sites(Http http, String software) {
        this.http = http;
        this.loaders = Http.encode(switch (software.toLowerCase(Locale.ROOT)) {
            case "folia" -> "[\"folia\"]";
            case "purpur" -> "[\"paper\",\"spigot\",\"bukkit\",\"purpur\"]";
            default -> "[\"paper\",\"spigot\",\"bukkit\"]";
        });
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

    /** Returns null when the page does not exist. */
    Listing load(String source) throws IOException {
        if (!SOURCE.matcher(source).matches()) {
            throw new IOException("Unknown kind of source: " + source);
        }
        String id = source.substring(source.indexOf(':') + 1);
        Listing listing = switch (source.substring(0, source.indexOf(':'))) {
            case "modrinth" -> modrinth(id);
            case "hangar" -> hangar(id);
            case "github" -> github(id);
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
                    !"release".equals(Json.text(version, "version_type")), Json.time(version, "date_published"),
                    Json.strings(version, "game_versions"), Json.text(file, "url"), "SHA-512",
                    Json.text(file, "hashes", "sha512"), page + "/version/" + Json.text(version, "id")));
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
            boolean prerelease = Json.strings(version, "channel", "flags").contains("UNSTABLE")
                    || Versions.isPrerelease(channel) || Versions.isPrerelease(name);
            releases.add(new Release(Json.text(version, "id"), name, prerelease, Json.time(version, "createdAt"),
                    Json.strings(version, "platformDependencies", "PAPER"), Json.text(download, "downloadUrl"),
                    "SHA-256", Json.text(download, "fileInfo", "sha256Hash"), page + "/versions/" + Http.encode(name)));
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

    private Listing github(String repository) throws IOException {
        JsonElement repo = http.get(GITHUB + repository);
        if (repo == null) {
            return null;
        }
        List<Release> releases = new ArrayList<>();
        for (JsonElement release : Json.list(http.get(GITHUB + repository + "/releases?per_page=20"))) {
            if (Json.flag(release, "draft")) {
                continue;
            }
            JsonElement jar = jar(Json.list(release, "assets"));
            String digest = Json.text(jar, "digest");
            String tag = Json.text(release, "tag_name");
            releases.add(new Release(Json.text(release, "id"), tag,
                    Json.flag(release, "prerelease") || Versions.isPrerelease(tag), Json.time(release, "published_at"),
                    List.of(), Json.text(jar, "browser_download_url"), "SHA-256",
                    digest != null && digest.startsWith("sha256:") ? digest.substring(7) : null,
                    Json.text(release, "html_url")));
        }
        String license = Json.text(repo, "license", "spdx_id");
        return new Listing("github:" + Json.text(repo, "full_name"), Json.text(repo, "name"),
                Json.text(repo, "html_url"), license, Json.text(repo, "license", "name"), Json.text(repo, "html_url"),
                releases, null);
    }

    /** The one jar for this kind of server, or null when it is not clear which one that is. */
    static JsonElement jar(List<JsonElement> assets) {
        List<JsonElement> jars = assets.stream().filter(asset -> {
            String name = String.valueOf(Json.text(asset, "name"));
            return name.endsWith(".jar") && !OTHER_PLATFORM.matcher(name).matches();
        }).toList();
        if (jars.size() > 1) {
            jars = jars.stream().filter(asset -> THIS_PLATFORM.matcher(Json.text(asset, "name")).matches()).toList();
        }
        return jars.size() == 1 ? jars.get(0) : null;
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
            releases.add(new Release(Json.text(latest, "id"), version, Versions.isPrerelease(version),
                    seconds == null ? Instant.EPOCH : Instant.ofEpochSecond(Long.parseLong(seconds)),
                    Json.strings(resource, "testedVersions"), null, null, null, page));
        }
        String code = Json.text(resource, "sourceCodeLink");
        return new Listing("spigot:" + id, Json.text(resource, "name"), page, null, null,
                code != null && code.startsWith("http") ? code : null, releases, null);
    }

    /** Many pages leave the licence out, or give only its text. The repository usually says which one it is. */
    private Listing withRepositoryLicense(Listing listing) {
        String repository = repository(listing.code());
        if (repository == null || Openness.of(listing) == Openness.OPEN || listing.source().startsWith("github:")) {
            return listing;
        }
        String license = githubLicenses.get(repository);
        if (license == null) {
            try {
                license = String.valueOf(Json.text(http.get(GITHUB + repository + "/license"), "license", "spdx_id"));
                githubLicenses.put(repository, license);
            } catch (IOException limited) {
                return listing;
            }
        }
        return Openness.of(license, null) == Openness.OPEN ? listing.withLicense(license, license) : listing;
    }
}
