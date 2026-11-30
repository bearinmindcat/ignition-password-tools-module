package io.github.bearinmindcat.passwordtools.common;

import com.inductiveautomation.ignition.common.GatewaySec;

/**
 * Passwords sent between client and Gateway are encrypted the same way Vision's login screen sends them
 * ({@code BasicAuthChallenge} uses {@link GatewaySec}). As with Vision's login, a Gateway connection over HTTPS is
 * what really protects them on the network.
 */
public final class Secret {

    private Secret() {
    }

    public static String seal(char[] password) {
        if (password == null) {
            return null;
        }
        try {
            return GatewaySec.encrypt(new String(password));
        } catch (Exception e) {
            throw new IllegalStateException("Couldn't encrypt the password", e);
        }
    }

    public static String open(String sealed) {
        if (sealed == null) {
            return null;
        }
        try {
            return GatewaySec.decrypt(sealed);
        } catch (Exception e) {
            throw new IllegalArgumentException("Couldn't decrypt the password", e);
        }
    }
}
