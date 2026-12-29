package io.github.paulogoncalves2002.pluginarr;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Compares the many ways plugins write their version numbers. */
final class Versions {
    private static final Pattern MINECRAFT = Pattern.compile("(?i)mc[-_ ]?\\d+(\\.\\d+)*");
    private static final Pattern NUMBER = Pattern.compile("\\d+(\\.\\d+)*");
    private static final Pattern PRERELEASE =
            Pattern.compile("(?i)(snapshot|alpha|beta|(?<![a-z])(dev|rc|pre)(?![a-z]))");

    private Versions() {
    }

    static boolean isPrerelease(String version) {
        return version != null && PRERELEASE.matcher(version).find();
    }

    /** True when both texts hold a number that can be compared. */
    static boolean comparable(String a, String b) {
        return !numbers(a).isEmpty() && !numbers(b).isEmpty();
    }

    /**
     * Negative when a is older than b. Build details after the main number ("7.0.17+2370") only count
     * between two pre-releases, so a release is never reported as older than itself.
     */
    static int compare(String a, String b) {
        int main = compareNumbers(numbers(a), numbers(b));
        if (main != 0) {
            return main;
        }
        boolean preA = isPrerelease(a);
        boolean preB = isPrerelease(b);
        if (preA != preB) {
            return preA ? -1 : 1;
        }
        return preA ? compareNumbers(suffix(a), suffix(b)) : 0;
    }

    private static int compareNumbers(List<BigInteger> a, List<BigInteger> b) {
        for (int i = 0; i < Math.max(a.size(), b.size()); i++) {
            BigInteger left = i < a.size() ? a.get(i) : BigInteger.ZERO;
            BigInteger right = i < b.size() ? b.get(i) : BigInteger.ZERO;
            int result = left.compareTo(right);
            if (result != 0) {
                return result;
            }
        }
        return 0;
    }

    private static String clean(String version) {
        return version == null ? "" : MINECRAFT.matcher(version.toLowerCase(Locale.ROOT)).replaceAll("");
    }

    private static List<BigInteger> numbers(String version) {
        Matcher matcher = NUMBER.matcher(clean(version));
        return matcher.find() ? split(matcher.group()) : List.of();
    }

    private static List<BigInteger> suffix(String version) {
        String text = clean(version);
        Matcher matcher = NUMBER.matcher(text);
        if (!matcher.find()) {
            return List.of();
        }
        return matcher.find() ? split(matcher.group()) : List.of();
    }

    private static List<BigInteger> split(String dotted) {
        List<BigInteger> parts = new ArrayList<>();
        for (String part : dotted.split("\\.")) {
            parts.add(new BigInteger(part));
        }
        return parts;
    }
}
