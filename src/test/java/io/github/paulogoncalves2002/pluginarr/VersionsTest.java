package io.github.paulogoncalves2002.pluginarr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

class VersionsTest {
    @ParameterizedTest
    @CsvSource({
        "5.12.1, 5.13.2, -1", "5.9, 5.10, -1", "26.3, 1.21.11, 1", "v2.6.20, bukkit-2.6.20, 0",
        "7.0.17+2370-e42d8bc, 7.0.17, 0", "3.8.0-77, 3.8.0, 0", "2.22.1-dev+27-e70bdb8, 2.22.0, 1",
        "2.22.1-dev+27-e70bdb8, 2.22.1, -1", "3.9-SNAPSHOT-Dev, 3.8, 1", "mc1.21.4-2.3.0, 2.3.1, -1",
        "2.0.0-beta.2, 2.0.0-beta.10, -1", "1.0, 1.0.0, 0", "1.0.0+1.21, 1.0.1, -1"})
    void compares(String a, String b, int expected) {
        assertEquals(expected, Integer.signum(Versions.compare(a, b)));
        assertEquals(-expected, Integer.signum(Versions.compare(b, a)));
    }

    @Test
    void tellsBetasFromAlphas() {
        assertEquals(Channel.ALPHA, Channel.of("3.9-SNAPSHOT-Dev"));
        assertEquals(Channel.ALPHA, Channel.of("2.0.0-alpha.3"));
        assertEquals(Channel.BETA, Channel.of("26.4-rc-1"));
        assertEquals(Channel.STABLE, Channel.of("Device 1.0"));
        assertEquals(Channel.BETA, Channel.of("v2.0", true));
        assertEquals(Channel.ALPHA, Channel.of("v2.0-dev", true));
    }

    @Test
    void knowsPrereleases() {
        assertTrue(Versions.isPrerelease("26.4-rc-1"));
        assertTrue(Versions.isPrerelease("2.22.1-dev+27"));
        assertTrue(Versions.isPrerelease("3.7-beta-10"));
        assertFalse(Versions.isPrerelease("5.5.53-bukkit"));
        assertFalse(Versions.isPrerelease("7.0.17+2370-e42d8bc"));
        assertFalse(Versions.comparable("unknown", "1.0"));
    }
}
