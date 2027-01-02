package io.github.paulogoncalves2002.pluginarr;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * What is known about one installed plugin.
 *
 * @param how how the page was found: "file", "chosen", "website", "known", "name", or null when it was not
 * @param moved whether the installed file is still the one from before the page was changed to or from a fork
 */
record Finding(InstalledPlugin plugin, Listing listing, String how, String error, boolean moved) {

    Finding(InstalledPlugin plugin, Listing listing, String how, String error) {
        this(plugin, listing, how, error, false);
    }


    /** What the plugin's authors say about one Minecraft version. */
    enum Support {
        /** The installed version declares it. */
        READY,
        /** A newer version of the plugin declares it. */
        AFTER_UPDATE,
        /** No version declares it. It may still work. */
        NOT_DECLARED,
        /** There is no page, or the page does not say. */
        UNKNOWN
    }

    /** A page found only by its name may belong to another plugin, so nothing is installed from it. */
    boolean confirmed() {
        return listing != null && !"name".equals(how);
    }

    /** The page is now another one, such as a fork's, and the installed file does not come from it. */
    private boolean moving() {
        return moved && listing.installedRelease() == null;
    }

    /** The published release that is installed: the same file, or else the same version number. */
    Release installed() {
        if (listing == null || moving()) {
            return null;
        }
        List<Release> releases = listing.releases();
        return releases.stream().filter(release -> release.id().equals(listing.installedRelease())).findFirst()
                .orElseGet(() -> releases.stream().filter(release ->
                        Versions.comparable(release.version(), plugin.version())
                                && Versions.isPrerelease(release.version()) == Versions.isPrerelease(plugin.version())
                                && Versions.compare(release.version(), plugin.version()) == 0).findFirst().orElse(null));
    }

    private boolean newer(Release release) {
        if (moving()) {
            return true;
        }
        if (Versions.comparable(plugin.version(), release.version())) {
            int order = Versions.compare(plugin.version(), release.version());
            if (order != 0) {
                return order < 0;
            }
        }
        // The same number, or none at all: only the dates can tell, and only when the installed file is known.
        if (listing.installedRelease() == null || release.id().equals(listing.installedRelease())) {
            return false;
        }
        Release mine = installed();
        return mine != null && !mine.version().equals(release.version())
                && release.published().isAfter(mine.published());
    }

    /** Another file with the installed version number, for a Minecraft version that the installed file leaves out. */
    private boolean sibling(Release release, String minecraft) {
        Release mine = installed();
        return listing.installedRelease() != null && mine != null && !mine.id().equals(release.id())
                && mine.version().equals(release.version()) && !supports(mine, minecraft) && supports(release, minecraft);
    }

    private Release newest(Channel channel, Predicate<Release> wanted) {
        return listing == null ? null : listing.releases().stream()
                .filter(release -> channel.takes(release.channel()))
                .filter(wanted).max(Comparator.comparing(Release::published)).orElse(null);
    }

    /** The newest version that suits this server. Sites without version data count as suitable. */
    Release update(String minecraft, Channel channel) {
        return newest(channel, release -> newer(release) && suits(release, minecraft) || sibling(release, minecraft));
    }

    /** The newest version of exactly one channel that suits this server, whether it is newer than the installed one or not. */
    Release newestOf(Channel channel, String minecraft) {
        return newest(channel, release -> release.channel() == channel && suits(release, minecraft));
    }

    private boolean suits(Release release, String minecraft) {
        return release.minecraft().isEmpty() || supports(release, minecraft);
    }

    /** A version newer than the update, whose authors do not declare this Minecraft version. */
    Release tooNew(String minecraft, Channel channel) {
        Release update = update(minecraft, channel);
        Release other = newest(channel, release ->
                newer(release) && !release.minecraft().isEmpty() && !supports(release, minecraft));
        return other == null || update != null && !other.published().isAfter(update.published()) ? null : other;
    }

    /** The versions between the installed one and another, newest first, that one included. */
    List<Release> until(Release target) {
        return listing.releases().stream()
                .filter(release -> release.id().equals(target.id()) || !moving() && newer(release)
                        && !release.published().isAfter(target.published())
                        && target.channel().takes(release.channel()))
                .sorted(Comparator.comparing(Release::published).reversed()).toList();
    }

    Support support(String minecraft) {
        if (!confirmed() || !listing.declaresMinecraft()) {
            return Support.UNKNOWN;
        }
        Release mine = installed();
        // Without the exact file, any file with the installed version number may be the installed one.
        if (mine != null && (supports(mine, minecraft) || listing.installedRelease() == null && listing.releases()
                .stream().anyMatch(r -> r.version().equals(mine.version()) && supports(r, minecraft)))) {
            return Support.READY;
        }
        if (listing.releases().stream().anyMatch(release ->
                supports(release, minecraft) && newer(release) || sibling(release, minecraft))) {
            return Support.AFTER_UPDATE;
        }
        return Support.NOT_DECLARED;
    }

    /** The newest Minecraft version that any release of the plugin declares. */
    String highestDeclared() {
        return listing == null ? null : listing.releases().stream().flatMap(release -> release.minecraft().stream())
                .max(Versions::compare).orElse(null);
    }

    /** SpigotMC only records "1.21", which covers 1.21.4 as well. */
    private boolean supports(Release release, String minecraft) {
        return release.declares(minecraft) || listing.source().startsWith("spigot:")
                && release.minecraft().stream().anyMatch(version -> minecraft.startsWith(version + "."));
    }

    /** Whether the release can be installed from here at all. */
    boolean installable(Release release) {
        return confirmed() && release != null && Http.downloadable(release.url());
    }

    /**
     * Whether the release may be installed with nobody looking. GitHub does not say which Minecraft versions a release
     * is for. In a private repository that is fine: the file itself still has to fit, and its author runs this server.
     */
    boolean automatic(Release release, String minecraft, Channel channel) {
        return installable(release) && release.hash() != null && channel.takes(release.channel())
                && (listing.hidden() || release.declares(minecraft));
    }
}
