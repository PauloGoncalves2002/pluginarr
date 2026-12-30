package io.github.paulogoncalves2002.pluginarr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class SitesTest {
    @Test
    void readsPageAddresses() {
        assertEquals("modrinth:luckperms", Sites.sourceOf("https://modrinth.com/plugin/luckperms/versions"));
        assertEquals("hangar:ViaVersion", Sites.sourceOf("https://hangar.papermc.io/ViaVersion/ViaVersion"));
        assertEquals("spigot:44462", Sites.sourceOf("https://www.spigotmc.org/resources/simple-elevators.44462/"));
        assertEquals("spigot:44462", Sites.sourceOf("https://www.spigotmc.org/resources/44462/updates"));
        assertEquals("github:a/b.c", Sites.sourceOf("https://github.com/a/b.c.git"));
        assertNull(Sites.sourceOf("https://example.com/github.com/a/b"));
    }

    @Test
    void picksTheJarForThisServer() {
        assertEquals("x-paper.jar", pick("x-paper.jar", "x-fabric.jar", "x-sources.jar"));
        assertEquals("x.jar", pick("x.jar", "x-velocity.jar"));
        assertNull(pick("one.jar", "two.jar"));
    }

    private static String pick(String... names) {
        StringBuilder json = new StringBuilder("[");
        for (String name : names) {
            json.append(json.length() > 1 ? "," : "").append("{\"name\":\"").append(name).append("\"}");
        }
        return Json.text(Sites.jar(Json.list(JsonParser.parseString(json + "]")), null), "name");
    }

    @Test
    void judgesLicences() {
        assertEquals(Openness.OPEN, Openness.of("GPL-3.0-only", null));
        assertEquals(Openness.OPEN, Openness.of("LGPL", null));
        assertEquals(Openness.SOURCE_AVAILABLE, Openness.of("LicenseRef-Custom", "https://github.com/a/b"));
        assertEquals(Openness.CLOSED, Openness.of("LicenseRef-All-Rights-Reserved", null));
        assertEquals(Openness.UNKNOWN, Openness.of(null, null));
    }

    @Test
    void downloadsOnlyFromKnownPlaces() {
        assertTrue(Http.downloadable("https://cdn.modrinth.com/data/a.jar"));
        assertFalse(Http.downloadable("http://cdn.modrinth.com/data/a.jar"));
        assertFalse(Http.downloadable("https://cdn.modrinth.com.evil.example/a.jar"));
        assertFalse(Http.downloadable(null));
    }
}
