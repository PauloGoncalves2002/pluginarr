package io.github.paulogoncalves2002.pluginarr;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** A plugin jar on disk and what it says about itself. */
record InstalledPlugin(String name, String version, String website, String description, String apiVersion,
                       int classVersion, List<String> depends, List<String> provides, Path file, String sha1,
                       String sha256) {

    /** Reads every plugin jar in a folder. Files that are not plugins are skipped. */
    static List<InstalledPlugin> scan(Path folder) throws IOException {
        List<InstalledPlugin> plugins = new ArrayList<>();
        if (!Files.isDirectory(folder)) {
            return plugins;
        }
        try (DirectoryStream<Path> jars = Files.newDirectoryStream(folder, "*.jar")) {
            for (Path jar : jars) {
                try {
                    InstalledPlugin plugin = read(jar);
                    if (plugin != null) {
                        plugins.add(plugin);
                    }
                } catch (IOException | RuntimeException broken) {
                    // A damaged jar must not hide the others; the server already reports it.
                }
            }
        }
        plugins.sort(Comparator.comparing(InstalledPlugin::name, String.CASE_INSENSITIVE_ORDER));
        return plugins;
    }

    /** Returns null when the jar holds no plugin description. */
    static InstalledPlugin read(Path jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry("paper-plugin.yml");
            if (entry == null) {
                entry = zip.getEntry("plugin.yml");
            }
            if (entry == null) {
                return null;
            }
            Object parsed;
            try (InputStream in = zip.getInputStream(entry)) {
                parsed = new Yaml(new SafeConstructor(new LoaderOptions())).load(in);
            }
            if (!(parsed instanceof Map<?, ?> yaml) || yaml.get("name") == null) {
                return null;
            }
            String main = text(yaml, "main");
            return new InstalledPlugin(text(yaml, "name"), text(yaml, "version"), text(yaml, "website"),
                    text(yaml, "description"), text(yaml, "api-version"), classVersion(zip, main),
                    names(yaml, "depend"), names(yaml, "provides"), jar,
                    hash(jar, "SHA-1"), hash(jar, "SHA-256"));
        }
    }

    private static int classVersion(ZipFile zip, String main) throws IOException {
        ZipEntry entry = zip.getEntry(main.replace('.', '/') + ".class");
        if (entry == null) {
            return 0;
        }
        try (InputStream in = zip.getInputStream(entry)) {
            byte[] head = in.readNBytes(8);
            return head.length < 8 ? 0 : (head[6] & 0xff) << 8 | head[7] & 0xff;
        }
    }

    private static String text(Map<?, ?> yaml, String key) {
        Object value = yaml.get(key);
        return value == null ? "" : value.toString().trim();
    }

    private static List<String> names(Map<?, ?> yaml, String key) {
        return yaml.get(key) instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of();
    }

    static String hash(Path file, String algorithm) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance(algorithm);
            byte[] buffer = new byte[65536];
            for (int read; (read = in.read(buffer)) > 0; ) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
