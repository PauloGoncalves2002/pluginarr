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
        /** The channel of plugins that do not have their own. Null until someone chooses; config.yml decides until then. */
        Channel channel;
        Map<String, Channel> channels = new TreeMap<>();
        /** The channel of the server software itself. */
        Channel server;
        /** What versions before 1.5.0 kept instead of channels. */
        Map<String, Boolean> betas;
        /** For each plugin that follows a fork, the source it had before. */
        Map<String, String> originals = new TreeMap<>();
        /** SHA-256 of the installed jar when a plugin was moved to or from a fork: that jar is to be replaced. */
        Map<String, String> replaced = new TreeMap<>();
        String githubToken;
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
        if (content.channels == null) {
            content.channels = new TreeMap<>();
        }
        if (content.betas != null) {
            content.betas.forEach((plugin, allowed) -> content.channels.putIfAbsent(plugin, allowed ? Channel.BETA : Channel.STABLE));
            content.betas = null;
        }
        if (content.originals == null) {
            content.originals = new TreeMap<>();
        }
        if (content.replaced == null) {
            content.replaced = new TreeMap<>();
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

    /** A null source goes back to searching for it. The plugin no longer counts as one that follows a fork. */
    synchronized void source(String plugin, String source) throws IOException {
        content.originals.remove(plugin);
        content.replaced.remove(plugin);
        if (source == null) {
            content.sources.remove(plugin);
        } else {
            content.sources.put(plugin, source);
        }
        save();
    }

    /** The channel chosen for a plugin, by itself or for all; null when nobody chose. */
    synchronized Channel channel(String plugin) {
        Channel own = content.channels.get(plugin);
        return own == null ? content.channel : own;
    }

    synchronized boolean hasOwnChannel(String plugin) {
        return content.channels.get(plugin) != null;
    }

    /** A null channel goes back to the general one. */
    synchronized void channel(String plugin, Channel channel) throws IOException {
        if (channel == null) {
            content.channels.remove(plugin);
        } else {
            content.channels.put(plugin, channel);
        }
        save();
    }

    /** Null until someone chooses. */
    synchronized Channel generalChannel() {
        return content.channel;
    }

    /** @param everyPlugin also for the plugins that have their own */
    synchronized void generalChannel(Channel channel, boolean everyPlugin) throws IOException {
        content.channel = channel;
        if (everyPlugin) {
            content.channels.clear();
        }
        save();
    }

    synchronized Channel serverChannel() {
        return content.server == null ? Channel.STABLE : content.server;
    }

    synchronized void serverChannel(Channel channel) throws IOException {
        content.server = channel;
        save();
    }

    /** The source a plugin had before it followed a fork, or null. */
    synchronized String original(String plugin) {
        return content.originals.get(plugin);
    }

    synchronized Map<String, String> replaced() {
        return Map.copyOf(content.replaced);
    }

    /** Takes a plugin's versions from a fork. The installed jar is then replaced whatever its version is. */
    synchronized void follow(InstalledPlugin plugin, String original, String fork) throws IOException {
        content.originals.put(plugin.name(), original);
        content.sources.put(plugin.name(), fork);
        content.replaced.put(plugin.name(), plugin.sha256());
        save();
    }

    /** Goes back to the source from before. A jar from the fork, if one was installed, is replaced. */
    synchronized void leaveFork(InstalledPlugin plugin) throws IOException {
        content.sources.put(plugin.name(), content.originals.remove(plugin.name()));
        if (plugin.sha256().equals(content.replaced.get(plugin.name()))) {
            content.replaced.remove(plugin.name());
        } else {
            content.replaced.put(plugin.name(), plugin.sha256());
        }
        save();
    }

    /** Null when none was given on the page. */
    synchronized String githubToken() {
        return content.githubToken;
    }

    synchronized void githubToken(String token) throws IOException {
        content.githubToken = token;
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
        Auth.hide(file);
    }

    /** Writes beside the file and then swaps, so a crash never leaves half a file. */
    static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Path fresh = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        Files.writeString(fresh, text);
        Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
