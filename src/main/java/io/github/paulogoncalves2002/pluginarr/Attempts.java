package io.github.paulogoncalves2002.pluginarr;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

/**
 * Limits wrong passwords: a few for each address, and a larger number for all addresses together, because
 * an attacker can have many. People who are signed in already are not affected.
 */
class Attempts {
    static final int EACH = 5;
    static final int ALL = 100;
    private static final long WINDOW = 15 * 60_000L;

    private final Clock clock;
    private final Map<String, Integer> failures = new HashMap<>();
    private int total;
    private long windowEnds;

    Attempts(Clock clock) {
        this.clock = clock;
    }

    /** Counts a try before the password is checked, so that many at the same moment are counted too. */
    synchronized boolean start(String address) {
        if (clock.millis() >= windowEnds) {
            reset();
            windowEnds = clock.millis() + WINDOW;
        }
        if (total >= ALL || failures.getOrDefault(address, 0) >= EACH) {
            return false;
        }
        total++;
        failures.merge(address, 1, Integer::sum);
        return true;
    }

    synchronized void succeeded(String address) {
        total = Math.max(0, total - failures.getOrDefault(address, 0));
        failures.remove(address);
    }

    /** Lets everyone try again, for when the person at the server console asks for a new password. */
    synchronized void reset() {
        failures.clear();
        total = 0;
    }
}
