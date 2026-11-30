package io.github.bearinmindcat.passwordtools.gateway;

import com.inductiveautomation.ignition.gateway.model.GatewayContext;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Optional settings in {@code password-tools.properties} in the Gateway's data folder (read again whenever the file
 * changes, no restart needed):
 *
 * <pre>
 * # Roles (in the project's user source) that may open the admin tools. Comma separated.
 * adminRoles=Administrator
 * # Warn this many days before a password expires.
 * warnDays=14
 * </pre>
 *
 * <p>The Settings tab of the Password Tools window writes {@code warnDays} here; {@code adminRoles} is only changed by
 * editing the file on the Gateway, so nobody can make themselves an admin from a client.
 */
final class Settings {
    static final String FILE_NAME = "password-tools.properties";
    static final String DEFAULT_ADMIN_ROLES = "Administrator";
    static final int DEFAULT_WARN_DAYS = 14;

    private static File loadedFile;
    private static long loadedStamp = Long.MIN_VALUE;
    private static Properties loaded = new Properties();

    private Settings() {
    }

    private static synchronized Properties props(GatewayContext context) {
        File file = new File(context.getSystemManager().getDataDir(), FILE_NAME);
        long stamp = file.isFile() ? file.lastModified() : -1;
        if (!file.equals(loadedFile) || stamp != loadedStamp) {
            Properties p = new Properties();
            if (stamp != -1) {
                try (InputStream in = new FileInputStream(file)) {
                    p.load(in);
                } catch (Exception e) {
                    PasswordRpcImpl.log().warn("Couldn't read " + file + "; using the defaults.", e);
                }
            }
            loaded = p;
            loadedFile = file;
            loadedStamp = stamp;
        }
        return loaded;
    }

    /** The role names as written in the file. */
    static Set<String> adminRoleNames(GatewayContext context) {
        String value = props(context).getProperty("adminRoles", DEFAULT_ADMIN_ROLES);
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Lower-cased role names, for comparing. */
    static Set<String> adminRoles(GatewayContext context) {
        return adminRoleNames(context).stream()
                .map(s -> s.toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    static int warnDays(GatewayContext context) {
        try {
            return Math.max(0, Integer.parseInt(props(context).getProperty("warnDays", "").trim()));
        } catch (NumberFormatException e) {
            return DEFAULT_WARN_DAYS;
        }
    }

    /** Saves {@code warnDays}, keeping the admin roles and anything else in the file. */
    static synchronized void setWarnDays(GatewayContext context, int days) throws IOException {
        Properties p = new Properties();
        p.putAll(props(context));
        File file = new File(context.getSystemManager().getDataDir(), FILE_NAME);
        String nl = System.lineSeparator();
        StringBuilder text = new StringBuilder()
                .append("# Password Tools settings (read again whenever this file changes, no restart needed).").append(nl)
                .append("# Roles (in the project's user source) that may open the admin tools. Comma separated.").append(nl)
                .append("adminRoles=").append(escape(p.getProperty("adminRoles", DEFAULT_ADMIN_ROLES))).append(nl)
                .append("# Warn this many days before a password expires (also set in the Password Tools window).").append(nl)
                .append("warnDays=").append(days).append(nl);
        for (String key : p.stringPropertyNames()) {
            if (!key.equals("adminRoles") && !key.equals("warnDays")) {
                text.append(escape(key)).append('=').append(escape(p.getProperty(key))).append(nl);
            }
        }
        Path target = file.toPath();
        Path temp = target.resolveSibling(FILE_NAME + ".tmp");
        Files.write(temp, text.toString().getBytes(StandardCharsets.ISO_8859_1));
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Escapes a key or value the way {@link Properties#load} reads it back (ASCII, with backslash-u for the rest). */
    private static String escape(String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\\' || ch == '=' || ch == ':' || ch == '#' || ch == '!' || (ch == ' ' && i == 0)) {
                out.append('\\').append(ch);
            } else if (ch == '\n') {
                out.append("\\n");
            } else if (ch == '\r') {
                out.append("\\r");
            } else if (ch < 0x20 || ch > 0x7e) {
                out.append(String.format("\\u%04x", (int) ch));
            } else {
                out.append(ch);
            }
        }
        return out.toString();
    }
}
