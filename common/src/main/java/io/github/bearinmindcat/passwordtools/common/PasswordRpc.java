package io.github.bearinmindcat.passwordtools.common;

import java.util.Map;

/**
 * What a Vision client can ask the Gateway. The Gateway answers for the user signed in to that client (read from the
 * client's Gateway session, never from an argument), and checks every password itself.
 *
 * <p>Passwords travel encrypted the way Vision's own login sends them ({@link Secret}). Results are plain maps of
 * strings, numbers, booleans and lists, so nothing module-specific has to be deserialized on either side.
 */
public interface PasswordRpc {

    /**
     * The signed-in user's password facts and the user source's policy (keys in {@link Keys}). Never contains a
     * password or a hash.
     */
    Map<String, Object> status();

    /**
     * Changes the signed-in user's own password. {@code current} and {@code next} are {@link Secret#seal sealed}.
     * The result has {@link Keys#OK} and {@link Keys#MESSAGE}.
     */
    Map<String, Object> changeOwn(String current, String next);

    /**
     * Admin only: the user source's users and how old their passwords are. {@code adminPassword} is the signed-in
     * admin's own password, sealed, checked again on every call. The result has {@link Keys#OK},
     * {@link Keys#MESSAGE} and {@link Keys#USERS}.
     */
    Map<String, Object> users(String adminPassword);

    /**
     * Admin only: one of the {@code ACTION_*} actions in {@link Keys} for {@code username} (ignored for
     * {@link Keys#ACTION_START_CLOCK_ALL}). {@code tempPassword} is sealed and only used by
     * {@link Keys#ACTION_TEMP_PASSWORD}. The result has {@link Keys#OK} and {@link Keys#MESSAGE}.
     */
    Map<String, Object> admin(String adminPassword, String action, String username, String tempPassword);

    /**
     * Admin only: sets the user source's Password Max Age ({@code maxAge} days, 0 = passwords never expire, at most
     * {@link Keys#MAX_AGE_LIMIT}) and how many days ahead people are warned ({@code warnDays}, at most
     * {@link Keys#WARN_DAYS_LIMIT}). The Max Age is Ignition's own Password Policy setting, so Ignition's sign-in
     * check uses the new value right away. The result has {@link Keys#OK} and {@link Keys#MESSAGE}.
     */
    Map<String, Object> saveSettings(String adminPassword, Integer maxAge, Integer warnDays);
}
