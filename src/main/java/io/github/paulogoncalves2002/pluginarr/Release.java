package io.github.paulogoncalves2002.pluginarr;

import java.time.Instant;
import java.util.List;

/**
 * One published version of a plugin.
 *
 * @param minecraft versions the author says it supports; empty when the site has no such field
 * @param url       direct download, or null when it can only be fetched by hand from the page
 * @param hash      null when the site publishes none
 */
record Release(String id, String version, boolean prerelease, Instant published, List<String> minecraft,
               String url, String hashAlgorithm, String hash, String page) {

    boolean declares(String minecraftVersion) {
        return minecraft.contains(minecraftVersion);
    }
}
