package io.github.paulogoncalves2002.pluginarr;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Puts new jars in the server's update folder. The server itself swaps them in when it next starts,
 * so a running plugin is never touched.
 */
class Installer {
    private final Http http;
    private final Path updates;
    private final Path backups;
    private final String minecraft;
    private final int javaVersion;
    private final int keep;

    Installer(Http http, Path updates, Path backups, String minecraft, int javaVersion, int keep) {
        this.http = http;
        this.updates = updates;
        this.backups = backups;
        this.minecraft = minecraft;
        this.javaVersion = javaVersion;
        this.keep = keep;
    }

    /** Jars waiting for the next start, by plugin name. */
    Map<String, InstalledPlugin> staged() throws IOException {
        Map<String, InstalledPlugin> staged = new HashMap<>();
        for (InstalledPlugin plugin : InstalledPlugin.scan(updates)) {
            staged.put(plugin.name(), plugin);
        }
        return staged;
    }

    void stage(InstalledPlugin current, Release release, List<InstalledPlugin> all) throws IOException {
        Path download = room();
        try {
            fetch(release, download);
            stage(current, download, all);
        } finally {
            Files.deleteIfExists(download);
        }
    }

    /** Somewhere to put a file before it is known to be right. */
    Path room() throws IOException {
        Files.createDirectories(updates);
        // Not named .jar, so the server ignores it if it stops halfway.
        return Files.createTempFile(updates, "download", ".part");
    }

    /** Replaces an installed plugin with a file that was given, at the next start. */
    void stage(InstalledPlugin current, Path file, List<InstalledPlugin> all) throws IOException {
        check(file, current, all);
        backup(current);
        place(file, current);
    }

    private void fetch(Release release, Path download) throws IOException {
        http.download(release.url(), download);
        if (release.hash() != null
                && !InstalledPlugin.hash(download, release.hashAlgorithm()).equalsIgnoreCase(release.hash())) {
            throw new IOException("The downloaded file is not the one the site published");
        }
    }

    /** Other plugins have to be installed first. */
    static class Missing extends IOException {
        final List<String> plugins;

        Missing(List<String> plugins) {
            super("It also needs: " + String.join(", ", plugins));
            this.plugins = plugins;
        }
    }

    /** The plugin is there already. */
    static class Present extends IOException {
        final String plugin;

        Present(String plugin) {
            super(plugin + " is already installed");
            this.plugin = plugin;
        }
    }

    /** Puts a plugin that is not installed yet beside the others. The server loads it when it next starts. */
    InstalledPlugin add(Release release, Path plugins) throws IOException {
        Path download = room();
        try {
            fetch(release, download);
            return add(download, plugins);
        } finally {
            Files.deleteIfExists(download);
        }
    }

    InstalledPlugin add(Path file, Path plugins) throws IOException {
        InstalledPlugin plugin = InstalledPlugin.read(file);
        if (plugin == null) {
            throw new IOException("The downloaded file is not a plugin");
        }
        folder(plugin.name());
        List<InstalledPlugin> all = InstalledPlugin.scan(plugins);
        for (InstalledPlugin other : all) {
            if (other.name().equalsIgnoreCase(plugin.name())) {
                throw new Present(other.name());
            }
            if (other.provides().contains(plugin.name())) {
                throw new IOException(plugin.name() + " is already installed, as part of " + other.name());
            }
        }
        checkServer(plugin);
        List<String> missing = missing(plugin, all, List.of());
        if (!missing.isEmpty()) {
            throw new Missing(missing);
        }
        Path target = plugins.resolve((plugin.name() + "-" + plugin.version()).replaceAll("[^A-Za-z0-9.+_-]", "_") + ".jar");
        Files.move(file, target);
        return InstalledPlugin.read(target);
    }

    private void checkServer(InstalledPlugin next) throws IOException {
        if (!next.apiVersion().isEmpty() && Versions.compare(next.apiVersion(), minecraft) > 0) {
            throw new IOException("This version needs Minecraft " + next.apiVersion());
        }
        int java = next.classVersion() - 44;
        if (java > javaVersion) {
            throw new IOException("This version needs Java " + java + " and the server runs Java " + javaVersion);
        }
    }

    private static List<String> missing(InstalledPlugin next, List<InstalledPlugin> all, List<String> accepted) {
        Set<String> present = new HashSet<>(accepted);
        for (InstalledPlugin plugin : all) {
            present.add(plugin.name());
            present.addAll(plugin.provides());
        }
        return next.depends().stream().filter(name -> !present.contains(name)).toList();
    }

    private void check(Path jar, InstalledPlugin current, List<InstalledPlugin> all) throws IOException {
        InstalledPlugin next = InstalledPlugin.read(jar);
        if (next == null || !next.name().equalsIgnoreCase(current.name())) {
            throw new IOException("The downloaded file is not the plugin " + current.name()
                    + (next == null ? "" : ", but " + next.name()));
        }
        checkServer(next);
        List<String> missing = missing(next, all, current.depends());
        if (!missing.isEmpty()) {
            throw new Missing(missing);
        }
    }

    /** The jar keeps its file name: older servers match updates by that name. */
    private void place(Path jar, InstalledPlugin current) throws IOException {
        cancel(current.name());
        Files.move(jar, updates.resolve(current.file().getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
    }

    boolean cancel(String name) throws IOException {
        InstalledPlugin waiting = staged().get(name);
        return waiting != null && Files.deleteIfExists(waiting.file());
    }

    private void backup(InstalledPlugin plugin) throws IOException {
        Path folder = folder(plugin.name());
        Files.createDirectories(folder);
        String version = plugin.version().replaceAll("[^A-Za-z0-9.+_-]", "_");
        Path copy = folder.resolve(version + "-" + plugin.sha1().substring(0, 8) + ".jar");
        Files.copy(plugin.file(), copy, StandardCopyOption.REPLACE_EXISTING);
        Files.setLastModifiedTime(copy, FileTime.fromMillis(System.currentTimeMillis()));
        List<Path> copies = jars(folder);
        for (Path old : copies.subList(Math.min(keep, copies.size()), copies.size())) {
            Files.delete(old);
        }
    }

    private Path folder(String plugin) throws IOException {
        if (!plugin.matches("[A-Za-z0-9 _.-]+") || plugin.startsWith(".")) {
            throw new IOException("Not a usable plugin name: " + plugin);
        }
        return backups.resolve(plugin);
    }

    /** Newest first. */
    private static List<Path> jars(Path folder) throws IOException {
        List<Path> jars = new ArrayList<>();
        if (Files.isDirectory(folder)) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.jar")) {
                files.forEach(jars::add);
            }
        }
        jars.sort(Comparator.comparingLong((Path jar) -> jar.toFile().lastModified()).reversed());
        return jars;
    }

    /** File names of the kept versions, newest first, without the one that is installed. */
    List<String> backups(InstalledPlugin plugin) {
        try {
            return jars(folder(plugin.name())).stream().map(jar -> jar.getFileName().toString())
                    .filter(name -> !name.endsWith("-" + plugin.sha1().substring(0, 8) + ".jar")).toList();
        } catch (IOException unusable) {
            return List.of();
        }
    }

    void rollback(InstalledPlugin current, String backup) throws IOException {
        if (!backups(current).contains(backup)) {
            throw new IOException("There is no such backup of " + current.name());
        }
        Files.createDirectories(updates);
        Path copy = Files.createTempFile(updates, "rollback", ".part");
        try {
            Files.copy(folder(current.name()).resolve(backup), copy, StandardCopyOption.REPLACE_EXISTING);
            backup(current);
            place(copy, current);
        } finally {
            Files.deleteIfExists(copy);
        }
    }
}
