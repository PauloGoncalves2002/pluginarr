package io.github.paulogoncalves2002.pluginarr;

import java.util.Locale;
import java.util.regex.Pattern;

/** Whether a plugin is open source, judged from its licence and its public code. */
enum Openness {
    /** An open source licence. */
    OPEN,
    /** The code can be read, but no open source licence was found. */
    SOURCE_AVAILABLE,
    /** All rights reserved and no public code. */
    CLOSED,
    UNKNOWN;

    private static final Pattern OPEN_LICENSE = Pattern.compile("(?i)^(mit|mit-0|apache|a?gpl|lgpl|mpl|bsd|0bsd|isc"
            + "|unlicense|epl|zlib|bsl-1\\.0|eupl|cc0|wtfpl|artistic-2|osl-3|ncsa|postgresql|upl|ms-pl|cecill)"
            + "([-_ .\\d].*)?$|(?i)^(gnu|the unlicense|mozilla public|the mit).*");
    private static final Pattern RESERVED = Pattern.compile("(?i).*(all[- _]rights[- _]reserved|^arr$).*");

    static Openness of(Listing listing) {
        return listing == null ? UNKNOWN : of(listing.license(), listing.code());
    }

    static Openness of(String license, String code) {
        String id = license == null ? "" : license.trim();
        if (OPEN_LICENSE.matcher(id).matches()) {
            return OPEN;
        }
        if (code != null && !code.isBlank()) {
            return SOURCE_AVAILABLE;
        }
        return RESERVED.matcher(id).matches() ? CLOSED : UNKNOWN;
    }

    String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
