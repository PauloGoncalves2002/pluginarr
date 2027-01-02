package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.regex.Pattern;

/** Outgoing requests to the plugin sites. */
class Http {
    /** Plugins are only ever downloaded from these hosts, also after a redirect. */
    private static final Set<String> DOWNLOAD_HOSTS = Set.of("cdn.modrinth.com", "hangarcdn.papermc.io",
            "hangar.papermc.io", "github.com", "objects.githubusercontent.com",
            "release-assets.githubusercontent.com");
    /** A file of a release. In a private repository only this address gives it, and only with a token. */
    private static final Pattern ASSET = Pattern.compile("https://api\\.github\\.com/repos/[A-Za-z0-9-]+/[A-Za-z0-9_.-]+/releases/assets/\\d+");
    private static final String LIMITED = "GitHub allows no more requests this hour";
    static final String NOT_ALLOWED = "The GitHub token needs read-only access to the contents of this repository";
    private static final long MAX_DOWNLOAD = 200L * 1024 * 1024;

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    /** For the requests with a token, which must not go along to wherever the answer points. */
    private final HttpClient direct = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private final String agent;
    /** From config.yml. One given on the page wins. */
    private final String configured;
    private volatile String githubToken;
    /** When GitHub's hourly limit starts over, or null. Until then it is not asked anything. */
    private volatile Instant limitedUntil;

    Http(String version, String githubToken) {
        this.agent = "PauloGoncalves2002/pluginarr/" + version + " (https://github.com/PauloGoncalves2002/pluginarr)";
        this.configured = githubToken;
        this.githubToken = githubToken;
    }

    /** Null or empty goes back to the one in config.yml. */
    void githubToken(String token) {
        githubToken = token == null || token.isBlank() ? configured : token;
        limitedUntil = null;
    }

    boolean hasGithubToken() {
        return githubToken != null && !githubToken.isBlank();
    }

    Instant limitedUntil() {
        Instant until = limitedUntil;
        return until == null || until.isBefore(Instant.now()) ? null : until;
    }

    /** Asking for the limit does not count towards it. */
    boolean accepts(String token) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.github.com/rate_limit"))
                .header("User-Agent", agent).header("Authorization", "Bearer " + token).timeout(Duration.ofSeconds(30)).build();
        int status = exchange(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        if (status != 200 && status != 401) {
            throw new IOException("api.github.com answered " + status);
        }
        return status == 200;
    }

    static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** Returns null when the site answers 404. */
    JsonElement get(String url) throws IOException {
        return send(request(url).GET().build());
    }

    JsonElement post(String url, String json) throws IOException {
        return send(request(url).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build());
    }

    void download(String url, Path target) throws IOException {
        if (ASSET.matcher(url).matches()) {
            downloadAsset(url, target);
            return;
        }
        checkDownload(URI.create(url));
        HttpResponse<InputStream> response = exchange(HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", agent).timeout(Duration.ofMinutes(5)).build(),
                HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            checkDownload(response.uri());
            save(response.statusCode(), in, target);
        }
    }

    /** GitHub sends the file itself, or says where it is for the next few minutes. */
    private void downloadAsset(String url, Path target) throws IOException {
        HttpRequest request = request(url).setHeader("Accept", "application/octet-stream").timeout(Duration.ofMinutes(5)).build();
        HttpResponse<InputStream> response = exchange(direct, request, HttpResponse.BodyHandlers.ofInputStream());
        String location = response.headers().firstValue("Location").orElse(null);
        try (InputStream in = response.body()) {
            if (response.statusCode() != 302 || location == null) {
                save(response.statusCode(), in, target);
                return;
            }
        }
        if (ASSET.matcher(location).matches()) {
            throw new IOException("GitHub did not say where the file is");
        }
        download(location, target);
    }

    private static void save(int status, InputStream in, Path target) throws IOException {
        if (status != 200) {
            throw new IOException("The download answered " + status);
        }
        copy(in, target, MAX_DOWNLOAD, "The download is larger than 200 MB");
    }

    static void copy(InputStream in, Path target, long most, String tooLarge) throws IOException {
        try (OutputStream out = Files.newOutputStream(target)) {
            byte[] buffer = new byte[65536];
            long total = 0;
            for (int read; (read = in.read(buffer)) > 0; ) {
                total += read;
                if (total > most) {
                    throw new IOException(tooLarge);
                }
                out.write(buffer, 0, read);
            }
        }
    }

    static boolean downloadable(String url) {
        if (url != null && ASSET.matcher(url).matches()) {
            return true;
        }
        try {
            checkDownload(URI.create(url));
            return true;
        } catch (IOException | IllegalArgumentException | NullPointerException refused) {
            return false;
        }
    }

    private static void checkDownload(URI uri) throws IOException {
        if (!"https".equals(uri.getScheme()) || !DOWNLOAD_HOSTS.contains(uri.getHost())) {
            throw new IOException("Not an accepted download address: " + uri.getHost());
        }
    }

    private HttpRequest.Builder request(String url) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", agent).header("Accept", "application/json").timeout(Duration.ofSeconds(30));
        if (url.startsWith("https://api.github.com/") && hasGithubToken()) {
            request.header("Authorization", "Bearer " + githubToken);
        }
        return request;
    }

    private JsonElement send(HttpRequest request) throws IOException {
        boolean github = "api.github.com".equals(request.uri().getHost());
        if (github && limitedUntil() != null) {
            throw new IOException(LIMITED);
        }
        HttpResponse<String> response = exchange(request, HttpResponse.BodyHandlers.ofString());
        if (github && response.statusCode() == 401) {
            throw new IOException("GitHub does not accept the token");
        }
        if (github && (response.statusCode() == 403 || response.statusCode() == 429)) {
            Instant reset = reset(response.headers());
            if (reset != null) {
                limitedUntil = reset;
                throw new IOException(LIMITED);
            }
            if (response.body().contains("not accessible")) {
                throw new IOException(NOT_ALLOWED);
            }
        }
        if (response.statusCode() == 404) {
            return null;
        }
        if (response.statusCode() != 200) {
            throw new IOException(request.uri().getHost() + " answered " + response.statusCode());
        }
        try {
            return JsonParser.parseString(response.body());
        } catch (JsonParseException notJson) {
            throw new IOException(request.uri().getHost() + " gave an unreadable answer", notJson);
        }
    }

    /** When GitHub says it can be asked again, or null when it refused for another reason. */
    static Instant reset(HttpHeaders headers) {
        long wait = headers.firstValueAsLong("Retry-After").orElse(-1);
        if (wait >= 0) {
            return Instant.now().plusSeconds(Math.min(wait, 3600));
        }
        long reset = headers.firstValueAsLong("X-RateLimit-Reset").orElse(-1);
        return reset < 0 || headers.firstValueAsLong("X-RateLimit-Remaining").orElse(1) != 0 ? null : Instant.ofEpochSecond(reset);
    }

    private <T> HttpResponse<T> exchange(HttpRequest request, HttpResponse.BodyHandler<T> handler) throws IOException {
        return exchange(client, request, handler);
    }

    private static <T> HttpResponse<T> exchange(HttpClient client, HttpRequest request, HttpResponse.BodyHandler<T> handler)
            throws IOException {
        try {
            return client.send(request, handler);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", stopped);
        }
    }
}
