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
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;

/** Outgoing requests to the plugin sites. */
class Http {
    /** Plugins are only ever downloaded from these hosts, also after a redirect. */
    private static final Set<String> DOWNLOAD_HOSTS = Set.of("cdn.modrinth.com", "hangarcdn.papermc.io",
            "hangar.papermc.io", "github.com", "objects.githubusercontent.com",
            "release-assets.githubusercontent.com");
    private static final long MAX_DOWNLOAD = 200L * 1024 * 1024;

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private final String agent;
    private final String githubToken;

    Http(String version, String githubToken) {
        this.agent = "PauloGoncalves2002/pluginarr/" + version + " (https://github.com/PauloGoncalves2002/pluginarr)";
        this.githubToken = githubToken;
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
        checkDownload(URI.create(url));
        HttpResponse<InputStream> response = exchange(HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", agent).timeout(Duration.ofMinutes(5)).build(),
                HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(target)) {
            checkDownload(response.uri());
            if (response.statusCode() != 200) {
                throw new IOException("The download answered " + response.statusCode());
            }
            byte[] buffer = new byte[65536];
            long total = 0;
            for (int read; (read = in.read(buffer)) > 0; ) {
                total += read;
                if (total > MAX_DOWNLOAD) {
                    throw new IOException("The download is larger than 200 MB");
                }
                out.write(buffer, 0, read);
            }
        }
    }

    static boolean downloadable(String url) {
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
        if (url.startsWith("https://api.github.com/") && githubToken != null && !githubToken.isBlank()) {
            request.header("Authorization", "Bearer " + githubToken);
        }
        return request;
    }

    private JsonElement send(HttpRequest request) throws IOException {
        HttpResponse<String> response = exchange(request, HttpResponse.BodyHandlers.ofString());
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

    private <T> HttpResponse<T> exchange(HttpRequest request, HttpResponse.BodyHandler<T> handler) throws IOException {
        try {
            return client.send(request, handler);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", stopped);
        }
    }
}
