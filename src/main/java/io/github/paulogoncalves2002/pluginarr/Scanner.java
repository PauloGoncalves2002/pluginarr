package io.github.paulogoncalves2002.pluginarr;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;

/** Finds the page of each installed plugin. */
class Scanner {
    private final Sites sites;
    /** Plugin name in lower case to source, for plugins whose own files do not say where they come from. */
    private final Map<String, String> known;

    Scanner(Sites sites, Map<String, String> known) {
        this.sites = sites;
        this.known = known;
    }

    List<Finding> scan(List<InstalledPlugin> plugins, Settings settings, IntConsumer progress) {
        Map<String, String> chosen = settings.sources();
        Map<String, String> replaced = settings.replaced();
        Map<String, Sites.Match> byHash = Map.of();
        String hashError = null;
        try {
            byHash = sites.modrinthByHash(plugins.stream().map(InstalledPlugin::sha1).toList());
        } catch (IOException failed) {
            hashError = failed.getMessage();
        }
        List<Finding> findings = new ArrayList<>();
        for (InstalledPlugin plugin : plugins) {
            Finding found = find(plugin, chosen.get(plugin.name()), byHash.get(plugin.sha1()), hashError);
            findings.add(new Finding(plugin, found.listing(), found.how(), found.error(),
                    plugin.sha256().equals(replaced.get(plugin.name()))));
            progress.accept(findings.size());
        }
        return findings;
    }

    private Finding find(InstalledPlugin plugin, String chosen, Sites.Match match, String hashError) {
        String error = hashError;
        List<Map.Entry<String, String>> attempts = new ArrayList<>();
        if (chosen != null) {
            attempts.add(Map.entry("chosen", chosen));
        } else {
            if (match != null) {
                attempts.add(Map.entry("file", match.source()));
            } else {
                try {
                    String hangar = sites.hangarByHash(plugin.sha256());
                    if (hangar != null) {
                        attempts.add(Map.entry("file", hangar));
                    }
                } catch (IOException failed) {
                    error = failed.getMessage();
                }
            }
            String fixed = known.get(plugin.name().toLowerCase(Locale.ROOT));
            if (fixed != null) {
                attempts.add(Map.entry("known", fixed));
            }
            String website = Sites.sourceOf(plugin.website());
            if (website != null) {
                attempts.add(Map.entry("website", website));
            }
            if (plugin.name().matches("[A-Za-z0-9_-]+")) {
                attempts.add(Map.entry("name", "modrinth:" + plugin.name().toLowerCase(Locale.ROOT)));
                attempts.add(Map.entry("name", "hangar:" + plugin.name()));
            }
        }
        Finding withoutReleases = null;
        for (Map.Entry<String, String> attempt : attempts) {
            try {
                Listing listing = sites.load(attempt.getValue(), plugin);
                if (listing == null) {
                    continue;
                }
                Finding finding = new Finding(plugin, recognise(listing, plugin, match), attempt.getKey(), null);
                if (!listing.releases().isEmpty() || chosen != null) {
                    return finding;
                }
                // Such a page still tells the licence, but another one may also have downloads.
                if (withoutReleases == null && finding.confirmed()) {
                    withoutReleases = finding;
                }
            } catch (IOException | RuntimeException failed) {
                error = failed.getMessage();
            }
        }
        return withoutReleases != null ? withoutReleases : new Finding(plugin, null, null, error);
    }

    private static Listing recognise(Listing listing, InstalledPlugin plugin, Sites.Match match) {
        for (Release release : listing.releases()) {
            if (match != null && release.id().equals(match.release())
                    || "SHA-256".equals(release.hashAlgorithm()) && plugin.sha256().equalsIgnoreCase(release.hash())) {
                return listing.withInstalled(release.id());
            }
        }
        return listing;
    }
}
