package io.github.paulogoncalves2002.pluginarr;

import java.util.List;

/**
 * A plugin's page on one of the download sites.
 *
 * @param source           "modrinth:slug", "hangar:slug", "github:owner/repo" or "spigot:id"
 * @param installedRelease id of the release whose file is the installed jar, or null when no file matched
 */
record Listing(String source, String title, String page, String license, String licenseName, String code,
               List<Release> releases, String installedRelease) {

    boolean declaresMinecraft() {
        return releases.stream().anyMatch(release -> !release.minecraft().isEmpty());
    }

    Listing withInstalled(String releaseId) {
        return new Listing(source, title, page, license, licenseName, code, releases, releaseId);
    }

    Listing withLicense(String id, String name) {
        return new Listing(source, title, page, id, name, code, releases, installedRelease);
    }
}
