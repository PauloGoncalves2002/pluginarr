package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * The password and the tokens. Only hashes reach the disk. Tokens are random and long, so a plain SHA-256
 * is enough for them. The password may be chosen by a person, so it gets a slow, salted hash.
 */
class Auth {
    enum Kind { SESSION, KEY, ACCESS, REFRESH }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MOST_CODES = 100;
    private static final Duration REUSE = Duration.ofDays(3);
    static final int SHORTEST_PASSWORD = 12;
    static final int LONGEST_PASSWORD = 200;
    private static final int ROUNDS = 600_000;
    private static final String SLOW = "pbkdf2-sha256";

    private static final class Entry {
        Kind kind;
        String label;
        /** Seconds; 0 never ends. */
        long expires;
    }

    private static final class Content {
        /** "pbkdf2-sha256:rounds:salt:hash", or the plain SHA-256 of a generated password from version 1.0. */
        String password;
        Map<String, Entry> tokens = new HashMap<>();
    }

    private record Code(String client, String redirect, String challenge, Instant expires) {
    }

    private final Path file;
    private final Content content;
    private final Map<String, Code> codes = new ConcurrentHashMap<>();
    /** The slow hash runs one at a time and apart from the rest, so guesses cannot use up the processor. */
    private final Object hashing = new Object();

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
    String newPassword() throws IOException {
        String password = random(18);
        setPassword(password);
        return password;
    }

    /** Signs everyone out as well. The caller checks the length. */
    void setPassword(String password) throws IOException {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        String stored = SLOW + ":" + ROUNDS + ":" + HexFormat.of().formatHex(salt) + ":"
                + slowHash(password, salt, ROUNDS);
        synchronized (this) {
            content.password = stored;
            content.tokens.clear();
            codes.clear();
            save();
        }
    }

    static boolean acceptable(String password) {
        int length = password == null ? 0 : clean(password).length();
        return length >= SHORTEST_PASSWORD && length <= LONGEST_PASSWORD;
    }

    boolean checkPassword(String password) {
        String stored;
        synchronized (this) {
            stored = content.password;
        }
        if (password == null || stored == null || password.length() > 2 * LONGEST_PASSWORD) {
            return false;
        }
        String[] parts = stored.split(":");
        if (parts.length != 4) {
            return same(stored, hash(password.trim()));
        }
        return same(parts[3], slowHash(password, HexFormat.of().parseHex(parts[2]), Integer.parseInt(parts[1])));
    }

    /** The same accented letter can be typed as one character or as two. */
    private static String clean(String password) {
        return Normalizer.normalize(password.trim(), Normalizer.Form.NFC);
    }

    private String slowHash(String password, byte[] salt, int rounds) {
        synchronized (hashing) {
            try {
                PBEKeySpec spec = new PBEKeySpec(clean(password).toCharArray(), salt, rounds, 256);
                return HexFormat.of().formatHex(
                        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded());
            } catch (GeneralSecurityException impossible) {
                throw new IllegalStateException(impossible);
            }
        }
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

    synchronized void end(String token) throws IOException {
        content.tokens.remove(hash(token));
        save();
    }

    /**
     * Whether a refresh token is good for new tokens. Its life ends soon after, not at once: a client may ask twice
     * at the same time, or lose the answer when the server restarts, and would have to sign in again.
     */
    synchronized boolean renew(String token, String label) throws IOException {
        if (!valid(token, Kind.REFRESH) || !content.tokens.get(hash(token)).label.equals(label)) {
            return false;
        }
        Entry entry = content.tokens.get(hash(token));
        entry.expires = Math.min(entry.expires, Instant.now().plus(REUSE).getEpochSecond());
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
        hide(file);
    }

    /** Only the server's own account may read the file. */
    static void hide(Path file) throws IOException {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException windows) {
            // Windows has no such permissions; the folder is as open as the server is.
        }
    }
}
