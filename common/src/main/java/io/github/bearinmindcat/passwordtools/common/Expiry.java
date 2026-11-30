package io.github.bearinmindcat.passwordtools.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Ignition's expiry rule, the same on the Gateway and in the client: a password stops working once more than
 * {@code maxAge} whole days have passed since the day it was set. A password date of 0 means Ignition has none (the
 * password then never expires); {@link Keys#FORCED_DATE} means an admin asked for a new one.
 */
public final class Expiry {

    private Expiry() {
    }

    /** Whole days from the day {@code date} falls on to today. */
    public static long daysSince(long date, ZoneId zone) {
        LocalDate set = Instant.ofEpochMilli(date).atZone(zone).toLocalDate();
        return ChronoUnit.DAYS.between(set, LocalDate.now(zone));
    }

    /** Days left (1 = it expires tomorrow, 0 or less = expired), or null when it doesn't expire. */
    public static Integer daysLeft(long date, int maxAge, ZoneId zone) {
        if (maxAge <= 0 || date <= 0) {
            return null;
        }
        return (int) Math.max(Integer.MIN_VALUE, maxAge + 1L - daysSince(date, zone));
    }

    /** The first day the password no longer works (local midnight), or 0 when it doesn't expire. */
    public static long expiresOn(long date, int maxAge, ZoneId zone) {
        if (maxAge <= 0 || date <= 0) {
            return 0;
        }
        LocalDate set = Instant.ofEpochMilli(date).atZone(zone).toLocalDate();
        return set.plusDays(maxAge + 1L).atStartOfDay(zone).toInstant().toEpochMilli();
    }

    /**
     * True when a real password date (not 0, not {@link Keys#FORCED_DATE}) would already be expired under
     * {@code maxAge}: what an admin needs to know before shortening the Max Age.
     */
    public static boolean olderThan(long date, int maxAge, ZoneId zone) {
        if (maxAge <= 0 || date <= Keys.FORCED_DATE) {
            return false;
        }
        return daysSince(date, zone) > maxAge;
    }
}
