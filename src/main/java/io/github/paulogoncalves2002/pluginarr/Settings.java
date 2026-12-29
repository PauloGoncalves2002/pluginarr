package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;

/** Choices made in the web page or through MCP, kept in a small JSON file. */
class Settings {
    enum Policy { AUTO, NOTIFY, IGNORE }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final class Content {
        Policy everyone = Policy.NOTIFY;
        Map<String, Policy> policies = new TreeMap<>();
        Map<String, String> sources = new TreeMap<>();
        /** Null until someone chooses; config.yml decides until then. */
        Boolean restart;
    }

    private final Path file;
    private final Content content;

    Settings(Path file) throws IOException {
        this.file = file;
        Content read = null;
        if (Files.exists(file)) {
            try {
                read = GSON.fromJson(Files.readString(file), Content.class);
            } catch (JsonParseException damaged) {
                throw new IOException(file + " is damaged: " + damaged.getMessage(), damaged);
            }
        }
        this.content = read == null ? new Content() : read;
        if (content.everyone == null) {
            content.everyone = Policy.NOTIFY;
        }
        if (content.policies == null) {
            content.policies = new TreeMap<>();
        }
        if (content.sources == null) {
            content.sources = new TreeMap<>();
        }
    }

    synchronized Policy general() {
        return content.everyone;
    }

    synchronized Policy policy(String plugin) {
        Policy own = content.policies.get(plugin);
        return own == null ? content.everyone : own;
    }

    synchronized boolean hasOwnPolicy(String plugin) {
        return content.policies.get(plugin) != null;
    }

    synchronized void general(Policy policy) throws IOException {
        content.everyone = policy;
        save();
    }

    /** A null policy goes back to the general one. */
    synchronized void policy(String plugin, Policy policy) throws IOException {
        if (policy == null) {
            content.policies.remove(plugin);
        } else {
            content.policies.put(plugin, policy);
        }
        save();
    }

    synchronized Map<String, String> sources() {
        return Map.copyOf(content.sources);
    }

    /** A null source goes back to searching for it. */
    synchronized void source(String plugin, String source) throws IOException {
        if (source == null) {
            content.sources.remove(plugin);
        } else {
            content.sources.put(plugin, source);
        }
        save();
    }

    synchronized boolean restart(boolean otherwise) {
        return content.restart == null ? otherwise : content.restart;
    }

    synchronized void allowRestart(boolean allowed) throws IOException {
        content.restart = allowed;
        save();
    }

    private void save() throws IOException {
        write(file, GSON.toJson(content));
    }

    /** Writes beside the file and then swaps, so a crash never leaves half a file. */
    static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Path fresh = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        Files.writeString(fresh, text);
        Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
