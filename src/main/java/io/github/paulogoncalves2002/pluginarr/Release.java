package io.github.paulogoncalves2002.pluginarr;

import java.time.Instant;
import java.util.List;

/**
 * One published version of a plugin.
 *
 * @param minecraft versions the author says it supports; empty when the site has no such field
 * @param url       direct download, or null when it can only be fetched by hand from the page
 * @param hash      null when the site publishes none
 * @param notes     what changed, usually Markdown; null when it has to be asked for apart
 */
record Release(String id, String version, boolean prerelease, Instant published, List<String> minecraft,
               String url, String hashAlgorithm, String hash, String page, String notes) {

    Release withNotes(String text) {
        return new Release(id, version, prerelease, published, minecraft, url, hashAlgorithm, hash, page, text);
    }

    boolean declares(String minecraftVersion) {
        return minecraft.contains(minecraftVersion);
    }
}
