package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/** Forgiving access to JSON that comes from elsewhere. */
final class Json {
    private Json() {
    }

    static JsonElement at(JsonElement json, String... path) {
        JsonElement current = json;
        for (String key : path) {
            if (current == null || !current.isJsonObject()) {
                return null;
            }
            current = current.getAsJsonObject().get(key);
        }
        return current == null || current.isJsonNull() ? null : current;
    }

    static String text(JsonElement json, String... path) {
        JsonElement value = at(json, path);
        return value == null || !value.isJsonPrimitive() ? null : value.getAsString();
    }

    static boolean flag(JsonElement json, String... path) {
        return "true".equals(text(json, path));
    }

    static List<JsonElement> list(JsonElement json, String... path) {
        JsonElement value = path.length == 0 ? json : at(json, path);
        return value != null && value.isJsonArray() ? value.getAsJsonArray().asList() : List.of();
    }

    static List<String> strings(JsonElement json, String... path) {
        List<String> texts = new ArrayList<>();
        for (JsonElement element : list(json, path)) {
            if (element.isJsonPrimitive()) {
                texts.add(element.getAsString());
            }
        }
        return texts;
    }

    static Instant time(JsonElement json, String... path) {
        String value = text(json, path);
        try {
            return value == null ? Instant.EPOCH : OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException odd) {
            return Instant.EPOCH;
        }
    }

    static JsonArray array(Iterable<String> texts) {
        JsonArray array = new JsonArray();
        texts.forEach(array::add);
        return array;
    }

    /** Builds an object from alternating names and values. */
    static JsonObject object(Object... pairs) {
        JsonObject object = new JsonObject();
        for (int i = 0; i < pairs.length; i += 2) {
            String key = (String) pairs[i];
            Object value = pairs[i + 1];
            if (value instanceof JsonElement json) {
                object.add(key, json);
            } else if (value instanceof Number number) {
                object.addProperty(key, number);
            } else if (value instanceof Boolean bool) {
                object.addProperty(key, bool);
            } else {
                object.addProperty(key, value == null ? null : value.toString());
            }
        }
        return object;
    }
}
