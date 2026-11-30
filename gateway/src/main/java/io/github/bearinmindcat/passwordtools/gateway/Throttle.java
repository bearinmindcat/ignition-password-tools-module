package io.github.bearinmindcat.passwordtools.gateway;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Wrong passwords typed into this module's windows, per user: after {@link #LIMIT} within {@link #WINDOW_MS} the
 * user has to wait. This is on top of the user source's own lockout (which the password checks also count toward),
 * so guessing through these windows is never easier than at the login screen, even with lockout turned off.
 */
final class Throttle {
    static final int LIMIT = 5;
    static final long WINDOW_MS = 15 * 60 * 1000L;

    private final Map<String, Deque<Long>> failures = new HashMap<>();

    /** Minutes to wait (rounded up), or 0 when the user may try. */
    synchronized long minutesToWait(String key) {
        Deque<Long> times = prune(key);
        if (times.size() < LIMIT) {
            return 0;
        }
        long waitMs = times.peekFirst() + WINDOW_MS - System.currentTimeMillis();
        return Math.max(1, (waitMs + 59_999) / 60_000);
    }

    synchronized void failed(String key) {
        prune(key).addLast(System.currentTimeMillis());
    }

    synchronized void succeeded(String key) {
        failures.remove(key);
    }

    private Deque<Long> prune(String key) {
        Deque<Long> times = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        long cutoff = System.currentTimeMillis() - WINDOW_MS;
        while (!times.isEmpty() && times.peekFirst() < cutoff) {
            times.removeFirst();
        }
        return times;
    }
}
