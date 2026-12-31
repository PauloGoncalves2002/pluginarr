package io.github.paulogoncalves2002.pluginarr;

import java.util.Locale;
import java.util.regex.Pattern;

/** How finished a version is, from the safest on. Taking one channel also takes the safer ones. */
enum Channel {
    STABLE, BETA, ALPHA;

    private static final Pattern ALPHAS = Pattern.compile("(?i)(snapshot|alpha|(?<![a-z])dev(?![a-z]))");
    private static final Pattern BETAS = Pattern.compile("(?i)(beta|(?<![a-z])(rc|pre)(?![a-z]))");

    /** Judges by a version number or by the name a site gives. Development builds count as alpha. */
    static Channel of(String text) {
        return text == null ? STABLE : ALPHAS.matcher(text).find() ? ALPHA : BETAS.matcher(text).find() ? BETA : STABLE;
    }

    /** For sites that also say apart that a version is not finished, without saying how far it is. */
    static Channel of(String text, boolean unfinished) {
        Channel channel = of(text);
        return unfinished && channel == STABLE ? BETA : channel;
    }

    boolean takes(Channel other) {
        return other.compareTo(this) <= 0;
    }

    String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
