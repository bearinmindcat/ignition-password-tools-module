package io.github.bearinmindcat.passwordtools.client;

import io.github.bearinmindcat.passwordtools.common.Keys;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** The colored box at the top of the window: when the signed-in user's password expires. */
final class StatusCard extends JPanel {
    private static final Color GREEN = new Color(46, 125, 50);
    private static final Color GREEN_BG = new Color(237, 246, 238);
    private static final Color AMBER = new Color(178, 106, 0);
    private static final Color AMBER_BG = new Color(255, 246, 229);
    private static final Color RED = new Color(176, 0, 32);
    private static final Color RED_BG = new Color(253, 236, 238);
    private static final Color GREY = new Color(107, 114, 128);
    private static final Color GREY_BG = new Color(243, 244, 246);
    private static final Color TEXT = new Color(31, 41, 55);
    private static final int TEXT_WIDTH = 440;

    private final JLabel headline = new JLabel(" ");
    private final JLabel detail = new JLabel(" ");

    StatusCard() {
        super(new BorderLayout(0, 3));
        headline.setFont(headline.getFont().deriveFont(Font.BOLD, headline.getFont().getSize2D() + 2f));
        headline.setForeground(TEXT);
        detail.setForeground(TEXT);
        add(headline, BorderLayout.NORTH);
        add(detail, BorderLayout.CENTER);
        paint(GREY, GREY_BG, "Checking with the Gateway...", " ");
    }

    void show(Map<String, Object> status) {
        if (!Rpc.ok(status)) {
            paint(RED, RED_BG, "Password Tools can't reach your account", Rpc.text(status, Keys.MESSAGE));
            return;
        }
        if (!Rpc.flag(status, Keys.SUPPORTED)) {
            paint(GREY, GREY_BG, "This password is kept outside Ignition", Rpc.text(status, Keys.MESSAGE));
            return;
        }
        long date = Rpc.number(status, Keys.PASSWORD_DATE);
        Integer maxAge = Rpc.integer(status, Keys.MAX_AGE);
        Integer daysLeft = Rpc.integer(status, Keys.DAYS_LEFT);
        Integer warnDays = Rpc.integer(status, Keys.WARN_DAYS);
        int age = maxAge == null ? 0 : maxAge;
        String changed = date > Keys.FORCED_DATE ? "Last changed " + Ui.date(date) + "." : "";

        if (date == Keys.FORCED_DATE && age > 0) {
            paint(RED, RED_BG, "An admin asked you to pick a new password",
                    "Change it below now, or Ignition asks for it at your next sign-in.");
        } else if (daysLeft != null && daysLeft <= 0) {
            paint(RED, RED_BG, "Your password has expired",
                    "Change it below now, or Ignition asks for it at your next sign-in. " + changed);
        } else if (daysLeft != null) {
            String when = "Expires " + Ui.day(Rpc.number(status, Keys.EXPIRES_ON)) + ". ";
            String head = daysLeft == 1 ? "Your password expires tomorrow" : "Your password expires in " + daysLeft + " days";
            boolean soon = warnDays != null && daysLeft <= warnDays;
            paint(soon ? AMBER : GREEN, soon ? AMBER_BG : GREEN_BG, head,
                    when + changed + " Passwords last " + Ui.duration(age) + ".");
        } else if (age > 0) {
            paint(GREY, GREY_BG, "Your password doesn't expire yet",
                    "It has no date in Ignition, so it doesn't expire until it's changed once. After that, passwords last "
                    + Ui.duration(age) + ".");
        } else {
            paint(GREY, GREY_BG, "Your password doesn't expire",
                    (changed + " Passwords in this user source never expire.").trim());
        }
    }

    private void paint(Color bar, Color background, String head, String text) {
        setBackground(background);
        setOpaque(true);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 5, 0, 0, bar),
                BorderFactory.createEmptyBorder(9, 12, 9, 12)));
        headline.setText(head);
        String body = text == null || text.isEmpty() ? " " : text;
        detail.setText("<html><div style='width:" + TEXT_WIDTH + "px'>" + Ui.escape(body) + "</div></html>");
        revalidate();
        repaint();
    }
}
