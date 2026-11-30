package io.github.bearinmindcat.passwordtools.client;

import io.github.bearinmindcat.passwordtools.common.Keys;
import java.util.Map;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * After sign-in: if the password expires within the warning days (14 unless the Gateway's settings say otherwise),
 * say so and offer to change it now. Ignition itself only notices at the next sign-in after it has expired.
 */
final class ExpiryCheck {
    /** Give Vision a moment to open the project's windows first, so the message sits on top of them. */
    private static final long DELAY_MS = 4000;
    private static volatile Thread thread;

    private ExpiryCheck() {
    }

    static void start() {
        stop();
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(DELAY_MS);
            } catch (InterruptedException e) {
                return;
            }
            Thread self = Thread.currentThread();
            Map<String, Object> status = Rpc.callNow(rpc -> rpc.status());
            if (self.isInterrupted() || !shouldWarn(status)) {
                return;
            }
            SwingUtilities.invokeLater(() -> {
                // Not after a sign-out (or a newer check) in the meantime.
                if (thread == self) {
                    warn(status);
                }
            });
        }, "PasswordTools-expiry-check");
        t.setDaemon(true);
        thread = t;
        t.start();
    }

    static void stop() {
        Thread t = thread;
        thread = null;
        if (t != null) {
            t.interrupt();
        }
    }

    static boolean shouldWarn(Map<String, Object> status) {
        if (!Rpc.ok(status) || !Rpc.flag(status, Keys.SUPPORTED)) {
            return false;
        }
        Integer daysLeft = Rpc.integer(status, Keys.DAYS_LEFT);
        Integer warnDays = Rpc.integer(status, Keys.WARN_DAYS);
        return daysLeft != null && warnDays != null && daysLeft <= warnDays;
    }

    private static void warn(Map<String, Object> status) {
        Integer daysLeft = Rpc.integer(status, Keys.DAYS_LEFT);
        boolean forced = Rpc.number(status, Keys.PASSWORD_DATE) == Keys.FORCED_DATE;
        String title;
        String text;
        if (daysLeft != null && daysLeft <= 0) {
            title = "Password Expired";
            text = forced
                    ? "An admin asked you to pick a new password.\nChange it now, or you won't be able to sign in next time."
                    : "Your password has expired.\nChange it now, or you won't be able to sign in next time.";
        } else {
            title = "Password Expires Soon";
            text = "Your password " + Ui.expiresIn(status) + ".\nAfter that you'll have to pick a new one before you can sign in.";
        }
        Object[] options = {"Change Now", "Later"};
        int choice = JOptionPane.showOptionDialog(Ui.owner(), text, title, JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (choice == 0) {
            PasswordToolsWindow.open(PasswordToolsWindow.Tab.MY_PASSWORD);
        }
    }
}
