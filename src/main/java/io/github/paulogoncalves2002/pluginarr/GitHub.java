package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Asks GitHub as little as possible, because it allows only 60 requests an hour without a token. Answers are kept on
 * the disk, so a restart costs nothing, and when GitHub refuses, the last answer is still there.
 */
class GitHub {
    private static final String REPOSITORIES = "https://api.github.com/repos/";
    /** What a repository is called and its licence hardly ever change. */
    private static final Duration ABOUT = Duration.ofDays(7);
    private static final Duration MISSING = Duration.ofHours(1);
    private static final Duration UNUSED = Duration.ofDays(30);
    private static final int MOST_NOTES = 20_000;

    private record Answer(Instant at, JsonElement body) {
    }

    private final Http http;
    private final Path file;
    private final Map<String, Answer> answers = new ConcurrentHashMap<>();
    /** Lists of releases from before this moment are asked for again. */
    private volatile Instant oldest = Instant.EPOCH;

    /** @param file where answers are kept, or null */
    GitHub(Http http, Path file) {
        this.http = http;
        this.file = file;
        if (file != null && Files.exists(file)) {
            try {
                JsonParser.parseString(Files.readString(file)).getAsJsonObject().entrySet().forEach(entry -> {
                    Instant at = Json.time(entry.getValue(), "at");
                    if (Json.at(entry.getValue(), "body") != null && at.isAfter(Instant.now().minus(UNUSED))) {
                        answers.put(entry.getKey(), new Answer(at, entry.getValue().getAsJsonObject().get("body")));
                    }
                });
            } catch (IOException | JsonParseException | IllegalStateException | NullPointerException damaged) {
                // Everything in it can be asked for again.
                answers.clear();
            }
        }
    }

    Http http() {
        return http;
    }

    void accept(Instant oldest) {
        this.oldest = oldest;
    }

    /** Another token may see other private repositories. */
    void forgetMissing() {
        answers.values().removeIf(answer -> answer.body().isJsonNull());
    }

    void save() throws IOException {
        if (file == null) {
            return;
        }
        JsonObject all = new JsonObject();
        answers.forEach((url, answer) -> {
            if (answer.body() != null && !answer.body().isJsonNull()) {
                all.add(url, Json.object("at", answer.at(), "body", answer.body()));
            }
        });
        Settings.write(file, all.toString());
    }

    /** Null when there is no such repository. */
    JsonElement repository(String name) throws IOException {
        return ask(name, Instant.now().minus(ABOUT), body -> Json.object("full_name", Json.text(body, "full_name"),
                "name", Json.text(body, "name"), "html_url", Json.text(body, "html_url"), "license", Json.at(body, "license"), "private", Json.flag(body, "private")));
    }

    JsonElement license(String name) throws IOException {
        return ask(name + "/license", Instant.now().minus(ABOUT), body -> Json.object("license", Json.at(body, "license")));
    }

    /** Null when they cannot be seen, which is not the same as none. */
    List<JsonElement> releases(String name) throws IOException {
        JsonElement releases = ask(name + "/releases?per_page=20", oldest, GitHub::shorten);
        return releases == null ? null : Json.list(releases);
    }

    List<JsonElement> forks(String name) throws IOException {
        return Json.list(http.get(REPOSITORIES + name + "/forks?sort=stargazers&per_page=100"));
    }

    private JsonElement ask(String path, Instant since, java.util.function.UnaryOperator<JsonElement> part) throws IOException {
        Answer known = answers.get(path);
        boolean missing = known != null && known.body().isJsonNull();
        if (known != null && !known.at().isBefore(since) && !(missing && known.at().isBefore(Instant.now().minus(MISSING)))) {
            return missing ? null : known.body();
        }
        try {
            JsonElement body = http.get(REPOSITORIES + path);
            answers.put(path, new Answer(Instant.now(), body == null ? JsonNull.INSTANCE : part.apply(body)));
            return body == null ? null : answers.get(path).body();
        } catch (IOException refused) {
            if (known != null && !missing) {
                return known.body();
            }
            throw refused;
        }
    }

    private static JsonElement shorten(JsonElement releases) {
        JsonArray list = new JsonArray();
        for (JsonElement release : Json.list(releases)) {
            JsonArray assets = new JsonArray();
            Json.list(release, "assets").forEach(asset -> assets.add(Json.object("name", Json.text(asset, "name"),
                    "digest", Json.text(asset, "digest"), "browser_download_url", Json.text(asset, "browser_download_url"),
                    "url", Json.text(asset, "url"))));
            String notes = Json.text(release, "body");
            list.add(Json.object("id", Json.text(release, "id"), "tag_name", Json.text(release, "tag_name"),
                    "draft", Json.flag(release, "draft"), "prerelease", Json.flag(release, "prerelease"),
                    "published_at", Json.text(release, "published_at"), "html_url", Json.text(release, "html_url"),
                    "body", notes == null || notes.length() <= MOST_NOTES ? notes : notes.substring(0, MOST_NOTES) + "…",
                    "assets", assets));
        }
        return list;
    }
}
