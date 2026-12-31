package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Asks PaperMC which server versions exist. */
class Paper {
    private static final String API = "https://fill.papermc.io/v3/projects/paper";
    private static final int MOST_VERSIONS = 5;
    private static final int MOST_BUILDS = 30;

    /** The newest build of one Minecraft version. */
    record Build(String minecraft, int number, String channel, int java) {
        Channel level() {
            return Channel.of(channel, !"STABLE".equals(channel) && !"RECOMMENDED".equals(channel));
        }
    }

    private final Http http;

    Paper(Http http) {
        this.http = http;
    }

    /** Minecraft versions after the given one, newest first, without pre-releases. */
    List<String> after(String minecraft) throws IOException {
        List<String> versions = new ArrayList<>();
        if (Json.at(http.get(API), "versions") instanceof JsonObject groups) {
            for (String group : groups.keySet()) {
                versions.addAll(Json.strings(groups, group));
            }
        }
        return versions.stream()
                .filter(version -> !Versions.isPrerelease(version) && Versions.compare(version, minecraft) > 0)
                .sorted((a, b) -> Versions.compare(b, a)).limit(MOST_VERSIONS).toList();
    }

    /** The newest builds of a version, newest first, with what changed in each. */
    JsonArray builds(String minecraft) throws IOException {
        JsonArray builds = new JsonArray();
        Json.list(http.get(API + "/versions/" + Http.encode(minecraft) + "/builds")).stream()
                .sorted(Comparator.comparingInt((JsonElement build) -> build.getAsJsonObject().get("id").getAsInt()).reversed())
                .limit(MOST_BUILDS).forEach(build -> builds.add(Json.object("build", Json.at(build, "id"),
                        "channel", Json.text(build, "channel"), "published", Json.time(build, "time"),
                        "changes", Json.array(Json.list(build, "commits").stream()
                                .map(commit -> String.valueOf(Json.text(commit, "message")).lines().findFirst().orElse(""))
                                .toList()))));
        return builds;
    }

    boolean exists(String minecraft, int build) throws IOException {
        return http.get(API + "/versions/" + Http.encode(minecraft) + "/builds/" + build) != null;
    }

    /** Returns null when that version has no builds yet. */
    Build latest(String minecraft) throws IOException {
        String url = API + "/versions/" + Http.encode(minecraft);
        JsonElement build = http.get(url + "/builds/latest");
        String number = Json.text(build, "id");
        if (number == null) {
            return null;
        }
        String java = Json.text(http.get(url), "version", "java", "version", "minimum");
        return new Build(minecraft, Integer.parseInt(number), Json.text(build, "channel"),
                java == null ? 0 : Integer.parseInt(java));
    }
}
