package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Finds plugins that are not installed yet, on the two sites that Pluginarr can install from. */
class Catalog {
    private static final String MODRINTH = "https://api.modrinth.com/v2";
    private static final String HANGAR = "https://hangar.papermc.io/api/v1/projects";
    private static final Pattern SOURCE = Pattern.compile("(modrinth|hangar):.*");
    private static final int EACH = 12;
    static final int MOST_PAGES = 1000;
    private static final int MOST_TEXT = 60_000;

    /** What the page calls a category, with the name each site has for it, or null. */
    private record Category(String modrinth, String hangar) {
    }

    private static final Map<String, Category> CATEGORIES = Map.of(
            "admin", new Category("management", "admin_tools"),
            "protection", new Category(null, "protection"),
            "economy", new Category("economy", "economy"),
            "chat", new Category("social", "chat"),
            "gameplay", new Category("game-mechanics", "gameplay"),
            "games", new Category("minigame", "games"),
            "worlds", new Category("worldgen", "world_management"),
            "travel", new Category("transportation", null),
            "speed", new Category("optimization", null));

    /** One page of a site's results, and how many results it has in all. */
    private record Found(List<JsonObject> plugins, long total) {
        static final Found NOTHING = new Found(List.of(), 0);
    }

    static final List<String> CATEGORY_NAMES = CATEGORIES.keySet().stream().sorted().toList();
    static final List<String> ORDERS = List.of("relevance", "downloads", "updated");

    private final Http http;
    private final List<String> loaders;

    Catalog(Http http, String software) {
        this.http = http;
        this.loaders = Sites.loaders(software);
    }

    static boolean covers(String source) {
        return source != null && Sites.SOURCE.matcher(source).matches() && SOURCE.matcher(source).matches();
    }

    /**
     * Searches both sites. When one does not answer, the other's results are still given. Each page has the same page
     * of both sites, so there are as many as the site with more results has.
     *
     * @param minecraft only plugins that declare this version, or null for all
     */
    JsonObject search(String text, String category, String order, String minecraft, int page) throws IOException {
        Category wanted = CATEGORIES.get(String.valueOf(category));
        String sort = ORDERS.contains(String.valueOf(order)) ? order : text.isBlank() ? "downloads" : "relevance";
        Found onModrinth = Found.NOTHING;
        Found onHangar = Found.NOTHING;
        JsonArray failed = new JsonArray();
        IOException last = null;
        if (wanted == null || wanted.modrinth() != null) {
            try {
                onModrinth = modrinth(text, wanted, sort, minecraft, page);
            } catch (IOException problem) {
                last = problem;
                failed.add("Modrinth");
            }
        }
        if (wanted == null || wanted.hangar() != null) {
            try {
                onHangar = hangar(text, wanted, sort, minecraft, page);
            } catch (IOException problem) {
                last = problem;
                failed.add("Hangar");
            }
        }
        List<JsonObject> modrinth = onModrinth.plugins();
        List<JsonObject> hangar = onHangar.plugins();
        if (last != null && modrinth.isEmpty() && hangar.isEmpty()) {
            throw last;
        }
        List<JsonObject> both = new ArrayList<>();
        for (int i = 0; i < Math.max(modrinth.size(), hangar.size()); i++) {
            if (i < modrinth.size()) {
                both.add(modrinth.get(i));
            }
            if (i < hangar.size()) {
                both.add(hangar.get(i));
            }
        }
        if (sort.equals("downloads")) {
            both.sort(Comparator.comparingLong((JsonObject plugin) -> plugin.get("downloads").getAsLong()).reversed());
        } else if (sort.equals("updated")) {
            both.sort(Comparator.comparing((JsonObject plugin) -> Json.time(plugin, "updated")).reversed());
        }
        // Many plugins are on both sites.
        Set<String> seen = new HashSet<>();
        JsonArray plugins = new JsonArray();
        both.stream().filter(plugin -> seen.add(plain(Json.text(plugin, "title")))).forEach(plugins::add);
        long pages = Math.min(MOST_PAGES, (Math.max(onModrinth.total(), onHangar.total()) + EACH - 1) / EACH);
        return Json.object("plugins", plugins, "page", page, "pages", pages, "more", page + 1 < pages, "failed", failed);
    }

    /** Two spellings of a plugin's name are the same when only case, spaces and signs differ. */
    static String plain(String name) {
        String letters = String.valueOf(name).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
        return letters.isEmpty() ? String.valueOf(name) : letters;
    }

    private Found modrinth(String text, Category category, String order, String minecraft, int page)
            throws IOException {
        JsonArray facets = new JsonArray();
        facets.add(Json.array(List.of("project_type:plugin")));
        facets.add(Json.array(loaders.stream().map(loader -> "categories:" + loader).toList()));
        if (category != null) {
            facets.add(Json.array(List.of("categories:" + category.modrinth())));
        }
        if (minecraft != null) {
            facets.add(Json.array(List.of("versions:" + minecraft)));
        }
        JsonElement found = http.get(MODRINTH + "/search?query=" + Http.encode(text) + "&index=" + order + "&limit=" + EACH
                + "&offset=" + page * EACH + "&facets=" + Http.encode(facets.toString()));
        List<JsonObject> plugins = new ArrayList<>();
        for (JsonElement hit : Json.list(found, "hits")) {
            String slug = Json.text(hit, "slug");
            plugins.add(Json.object("source", "modrinth:" + slug, "title", Json.text(hit, "title"),
                    "author", Json.text(hit, "author"), "description", Json.text(hit, "description"),
                    "icon", picture(Json.text(hit, "icon_url")), "downloads", number(hit, "downloads"),
                    "updated", Json.time(hit, "date_modified"), "license", Json.text(hit, "license"),
                    "open_source", Openness.of(Json.text(hit, "license"), null).key(),
                    "page", "https://modrinth.com/plugin/" + slug));
        }
        return new Found(plugins, number(found, "total_hits"));
    }

    private Found hangar(String text, Category category, String order, String minecraft, int page)
            throws IOException {
        String sort = switch (order) {
            case "downloads" -> "&sort=-downloads";
            case "updated" -> "&sort=-updated";
            default -> "";
        };
        JsonElement found = http.get(HANGAR + "?limit=" + EACH + "&offset=" + page * EACH + "&platform=PAPER"
                + (text.isBlank() ? "" : "&query=" + Http.encode(text)) + sort
                + (minecraft == null ? "" : "&version=" + Http.encode(minecraft))
                + (category == null ? "" : "&category=" + category.hangar()));
        List<JsonObject> plugins = new ArrayList<>();
        for (JsonElement project : Json.list(found, "result")) {
            String license = Json.text(project, "settings", "license", "type");
            String name = Json.text(project, "settings", "license", "name");
            plugins.add(Json.object("source", "hangar:" + Json.text(project, "namespace", "slug"),
                    "title", Json.text(project, "name"), "author", Json.text(project, "namespace", "owner"),
                    "description", Json.text(project, "description"), "icon", picture(Json.text(project, "avatarUrl")),
                    "downloads", number(project, "stats", "downloads"), "updated", Json.time(project, "lastUpdated"),
                    "license", name == null || name.isBlank() ? license : name,
                    "open_source", Openness.of(license, name).key(),
                    "page", "https://hangar.papermc.io/" + Json.text(project, "namespace", "owner") + "/"
                            + Json.text(project, "namespace", "slug")));
        }
        return new Found(plugins, number(found, "pagination", "count"));
    }

    /** The long description and the pictures of one plugin. Null when the page does not exist. */
    JsonObject about(String source) throws IOException {
        String id = Http.encode(source.substring(source.indexOf(':') + 1));
        JsonObject about;
        String body;
        JsonArray pictures = new JsonArray();
        if (source.startsWith("modrinth:")) {
            JsonElement project = http.get(MODRINTH + "/project/" + id);
            if (project == null) {
                return null;
            }
            Json.list(project, "gallery").stream()
                    .sorted(Comparator.comparing(picture -> !Json.flag(picture, "featured"))).limit(12)
                    .forEach(picture -> pictures.add(Json.object("url", picture(Json.text(picture, "url")),
                            "title", Json.text(picture, "title"))));
            body = Json.text(project, "body");
            about = Json.object("description", Json.text(project, "description"),
                    "icon", picture(Json.text(project, "icon_url")), "downloads", number(project, "downloads"),
                    "wiki", Json.text(project, "wiki_url"), "issues", Json.text(project, "issues_url"),
                    "discord", Json.text(project, "discord_url"));
        } else {
            JsonElement project = http.get(HANGAR + "/" + id);
            if (project == null) {
                return null;
            }
            body = Json.text(project, "mainPageContent");
            about = Json.object("description", Json.text(project, "description"),
                    "icon", picture(Json.text(project, "avatarUrl")), "downloads", number(project, "stats", "downloads"));
        }
        about.addProperty("body", body == null ? "" : body.length() > MOST_TEXT ? body.substring(0, MOST_TEXT) + "…" : body);
        about.add("pictures", pictures);
        return about;
    }

    private static String picture(String url) {
        return url != null && url.startsWith("https://") ? url : null;
    }

    private static long number(JsonElement json, String... path) {
        String text = Json.text(json, path);
        return text == null || !text.matches("\\d{1,18}") ? 0 : Long.parseLong(text);
    }
}
