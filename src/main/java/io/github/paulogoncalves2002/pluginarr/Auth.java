package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Passwords and tokens. All of them are random and long, never chosen by a person, so they cannot be
 * guessed and a plain SHA-256 is enough to store them. Only those hashes reach the disk.
 */
class Auth {
    enum Kind { SESSION, KEY, ACCESS, REFRESH }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MOST_CODES = 100;

    private static final class Entry {
        Kind kind;
        String label;
        /** Seconds; 0 never ends. */
        long expires;
    }

    private static final class Content {
        String password;
        Map<String, Entry> tokens = new HashMap<>();
    }

    private record Code(String client, String redirect, String challenge, Instant expires) {
    }

    private final Path file;
    private final Content content;
    private final Map<String, Code> codes = new ConcurrentHashMap<>();

    Auth(Path file) throws IOException {
        this.file = file;
        Content read = null;
        if (Files.exists(file)) {
            try {
                read = GSON.fromJson(Files.readString(file), Content.class);
            } catch (JsonParseException damaged) {
                throw new IOException(file + " is damaged: " + damaged.getMessage(), damaged);
            }
        }
        content = read == null ? new Content() : read;
        if (content.tokens == null) {
            content.tokens = new HashMap<>();
        }
    }

    synchronized boolean hasPassword() {
        return content.password != null;
    }

    /** Makes a new password and signs everyone out, connected MCP clients included. */
    synchronized String newPassword() throws IOException {
        String password = random(18);
        content.password = hash(password);
        content.tokens.clear();
        codes.clear();
        save();
        return password;
    }

    synchronized boolean checkPassword(String password) {
        return password != null && content.password != null && same(content.password, hash(password.trim()));
    }

    synchronized String issue(Kind kind, String label, Duration life) throws IOException {
        long now = Instant.now().getEpochSecond();
        content.tokens.values().removeIf(entry -> entry.expires != 0 && entry.expires < now);
        if (kind == Kind.KEY) {
            content.tokens.values().removeIf(entry -> entry.kind == Kind.KEY);
        }
        String token = random(32);
        Entry entry = new Entry();
        entry.kind = kind;
        entry.label = label;
        entry.expires = life == null ? 0 : now + life.toSeconds();
        content.tokens.put(hash(token), entry);
        save();
        return token;
    }

    synchronized boolean valid(String token, Kind... kinds) {
        Entry entry = token == null ? null : content.tokens.get(hash(token));
        if (entry == null || entry.expires != 0 && entry.expires < Instant.now().getEpochSecond()) {
            return false;
        }
        for (Kind kind : kinds) {
            if (entry.kind == kind) {
                return true;
            }
        }
        return false;
    }

    synchronized boolean hasKey() {
        return content.tokens.values().stream().anyMatch(entry -> entry.kind == Kind.KEY);
    }

    /** Ends a token. Returns false when it was not valid, so a refresh token works only once. */
    synchronized boolean spend(String token, Kind kind, String label) throws IOException {
        if (!valid(token, kind) || label != null && !label.equals(content.tokens.get(hash(token)).label)) {
            return false;
        }
        content.tokens.remove(hash(token));
        save();
        return true;
    }

    String code(String client, String redirect, String challenge) {
        codes.values().removeIf(code -> code.expires().isBefore(Instant.now()));
        if (codes.size() >= MOST_CODES) {
            codes.clear();
        }
        String code = random(32);
        codes.put(hash(code), new Code(hash(client), redirect, challenge, Instant.now().plusSeconds(300)));
        return code;
    }

    boolean redeem(String code, String client, String redirect, String verifier) {
        if (code == null || client == null || verifier == null) {
            return false;
        }
        Code stored = codes.remove(hash(code));
        return stored != null && stored.expires().isAfter(Instant.now()) && stored.client().equals(hash(client))
                && stored.redirect().equals(redirect) && same(stored.challenge(), challenge(verifier));
    }

    static String challenge(String verifier) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(sha256(verifier));
    }

    private static boolean same(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static String random(int bytes) {
        byte[] data = new byte[bytes];
        RANDOM.nextBytes(data);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    private static String hash(String text) {
        return HexFormat.of().formatHex(sha256(text));
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private void save() throws IOException {
        Settings.write(file, GSON.toJson(content));
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException windows) {
            // Windows has no such permissions; the file holds only hashes.
        }
    }
}
