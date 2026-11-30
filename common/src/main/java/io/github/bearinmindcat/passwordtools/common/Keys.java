package io.github.bearinmindcat.passwordtools.common;

/** Module ID and the keys of the maps {@link PasswordRpc} returns. */
public final class Keys {
    public static final String MODULE_ID = "io.github.bearinmindcat.passwordtools";

    // Every result
    public static final String OK = "ok";
    public static final String MESSAGE = "message";

    // status()
    public static final String SIGNED_IN = "signedIn";
    public static final String USERNAME = "username";
    public static final String USER_SOURCE = "userSource";
    /** True when the user source keeps its own passwords (Ignition's Internal type), so they can be changed here. */
    public static final String SUPPORTED = "supported";
    /** Password Max Age in days; 0 means passwords never expire. */
    public static final String MAX_AGE = "maxAge";
    public static final String MIN_LENGTH = "minLength";
    /** How many kinds of character a password needs: lowercase, uppercase, digits, other. */
    public static final String COMPLEXITY = "complexity";
    /** How many earlier passwords can't be used again. */
    public static final String HISTORY = "history";
    /** When the password was last set (epoch milliseconds); 0 when Ignition has no date (it then never expires). */
    public static final String PASSWORD_DATE = "passwordDate";
    /** Days until the password expires (1 = it expires tomorrow); absent when it doesn't expire. */
    public static final String DAYS_LEFT = "daysLeft";
    /** The first day the password no longer works (epoch milliseconds, local midnight); absent when it doesn't expire. */
    public static final String EXPIRES_ON = "expiresOn";
    /** Show the warning when {@link #DAYS_LEFT} is at most this. */
    public static final String WARN_DAYS = "warnDays";
    /** The signed-in user may open the admin tools. */
    public static final String ADMIN = "admin";

    // users()
    public static final String USERS = "users";
    public static final String NAME = "name";
    /** An admin forced a change at the next sign-in (the password date is set to the earliest possible). */
    public static final String FORCED = "forced";

    // admin()
    public static final String ACTION_FORCE = "force";
    public static final String ACTION_TEMP_PASSWORD = "temp";
    public static final String ACTION_START_CLOCK = "startClock";
    public static final String ACTION_START_CLOCK_ALL = "startClockAll";

    // saveSettings()
    /** The longest Password Max Age the Settings tab offers: 10 years. */
    public static final int MAX_AGE_LIMIT = 3650;
    /** The longest warning the Settings tab offers. */
    public static final int WARN_DAYS_LIMIT = 365;

    /** The password date an admin's "force a change" stores: earlier than any real one, but above 0 (0 = no date). */
    public static final long FORCED_DATE = 1L;

    private Keys() {
    }
}
