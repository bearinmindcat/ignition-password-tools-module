package io.github.bearinmindcat.passwordtools.client;

import com.inductiveautomation.ignition.client.model.ClientContext;
import io.github.bearinmindcat.passwordtools.common.Keys;
import java.awt.Color;
import java.awt.Window;
import java.awt.KeyboardFocusManager;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.KeyStroke;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Shared bits of the windows: their owner, wording of dates and the policy, and closing them at sign-out. */
final class Ui {
    static final Color ERROR = new Color(176, 0, 32);
    static final Color OK = new Color(0, 110, 50);
    static final Color MUTED = new Color(95, 102, 115);
    static final Color AMBER_TEXT = new Color(150, 85, 0);
    static final Color PANEL = new Color(246, 247, 249);
    static final Color LINE = new Color(214, 218, 224);

    private static final List<JDialog> OPEN = new ArrayList<>();

    private Ui() {
    }

    /** The window to put dialogs over: the focused one, else the client's main window. */
    static Window owner() {
        Window active = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
        if (active != null && active.isShowing()) {
            return active;
        }
        ClientContext context = ClientHook.context();
        RootPaneContainer main = context == null ? null : context.getRootPaneContainer();
        if (main instanceof Window) {
            return (Window) main;
        }
        if (main != null && main.getRootPane() != null) {
            return SwingUtilities.getWindowAncestor(main.getRootPane());
        }
        return null;
    }

    static void track(JDialog dialog) {
        OPEN.add(dialog);
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                OPEN.remove(dialog);
            }
        });
        // Esc closes, as in Vision's own dialogs.
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    static void closeAll() {
        SwingUtilities.invokeLater(() -> new ArrayList<>(OPEN).forEach(JDialog::dispose));
    }

    static String date(long millis) {
        return new SimpleDateFormat("MMM d, yyyy").format(new Date(millis));
    }

    static String day(long millis) {
        return new SimpleDateFormat("EEEE, MMM d").format(new Date(millis));
    }

    /** "in 5 days (Friday, Dec 5)", "tomorrow (Friday, Dec 5)", or "" when it doesn't expire. */
    static String expiresIn(Map<String, Object> status) {
        Integer daysLeft = Rpc.integer(status, Keys.DAYS_LEFT);
        if (daysLeft == null) {
            return "";
        }
        long on = Rpc.number(status, Keys.EXPIRES_ON);
        if (daysLeft <= 0) {
            return "has expired";
        }
        return (daysLeft == 1 ? "expires tomorrow" : "expires in " + daysLeft + " days") + " (" + day(on) + ")";
    }

    /** The policy as short lines, e.g. "At least 8 characters". */
    static List<String> rules(Map<String, Object> status) {
        List<String> lines = new ArrayList<>();
        Integer min = Rpc.integer(status, Keys.MIN_LENGTH);
        Integer complexity = Rpc.integer(status, Keys.COMPLEXITY);
        Integer history = Rpc.integer(status, Keys.HISTORY);
        if (min != null && min > 1) {
            lines.add("At least " + min + " characters");
        }
        if (complexity != null && complexity > 1) {
            String all = "lowercase letters, uppercase letters, numbers, symbols";
            String[] words = {"", "one", "two", "three"};
            lines.add(complexity >= 4 ? "All of: " + all : "At least " + words[complexity] + " of: " + all);
        }
        if (history != null && history > 0) {
            lines.add(history == 1 ? "Different from your last password" : "Not one of your last " + history + " passwords");
        }
        lines.add("Different from your current password");
        return lines;
    }

    /** Puts the keyboard focus in {@code field} when its dialog opens (option panes otherwise focus their OK button). */
    static void focusOnShow(JComponent field) {
        field.addAncestorListener(new javax.swing.event.AncestorListener() {
            @Override
            public void ancestorAdded(javax.swing.event.AncestorEvent e) {
                SwingUtilities.invokeLater(field::requestFocusInWindow);
                field.removeAncestorListener(this);
            }

            @Override
            public void ancestorRemoved(javax.swing.event.AncestorEvent e) {
            }

            @Override
            public void ancestorMoved(javax.swing.event.AncestorEvent e) {
            }
        });
    }

    static JLabel wrapped(String text, int width) {
        JLabel label = new JLabel("<html><div style='width:" + width + "px'>" + escape(text) + "</div></html>");
        label.setFont(UIManager.getFont("Label.font"));
        return label;
    }

    static String escape(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** Fixes a wrapped label's size to {@code lines} lines of {@code width}, text at the top. */
    static void reserveLines(JLabel label, int lines, int width) {
        java.awt.FontMetrics fm = label.getFontMetrics(label.getFont());
        java.awt.Dimension size = new java.awt.Dimension(width + 8, fm.getHeight() * lines + 2);
        label.setPreferredSize(size);
        label.setMinimumSize(size);
        label.setVerticalAlignment(javax.swing.SwingConstants.TOP);
    }

    static String orBlank(String text) {
        return text == null ? "" : text;
    }

    /** "1 day", "90 days". */
    static String days(int days) {
        return days == 1 ? "1 day" : days + " days";
    }

    /** {@link #days} plus a rounder figure: "90 days (about 3 months)", "365 days (1 year)", "14 days (2 weeks)". */
    static String duration(int days) {
        String plain = days(days);
        if (days >= 365 && days % 365 == 0) {
            int years = days / 365;
            return plain + (years == 1 ? " (1 year)" : " (" + years + " years)");
        }
        if (days >= 548) {
            return plain + " (about " + (Math.round(days / 365.25 * 10) / 10.0) + " years)";
        }
        if (days >= 45) {
            long months = Math.round(days / 30.44);
            return plain + (months == 1 ? " (about a month)" : " (about " + months + " months)");
        }
        if (days >= 14 && days % 7 == 0) {
            return plain + " (" + days / 7 + " weeks)";
        }
        return plain;
    }
}
