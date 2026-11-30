package io.github.bearinmindcat.passwordtools.gateway;

import com.inductiveautomation.ignition.gateway.model.GatewayContext;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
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
}
