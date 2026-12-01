package io.github.bearinmindcat.passwordtools.client;

import io.github.bearinmindcat.passwordtools.common.Expiry;
import io.github.bearinmindcat.passwordtools.common.Keys;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.text.DefaultFormatter;

/**
 * The Settings tab (admins): how long passwords last (Ignition's own Password Max Age, 0 to 3650 days) and how many
 * days ahead people are warned. The other Password Policy rules are shown, but changed on the Gateway's config pages.
 */
final class SettingsPanel extends AdminTabPanel {
    private static final int TEXT_WIDTH = 560;
    private static final int[] PRESETS = {0, 30, 60, 90, 180, 365};

    private final SpinnerNumberModel ageModel = new SpinnerNumberModel(0, 0, Keys.MAX_AGE_LIMIT, 1);
    private final SpinnerNumberModel warnModel = new SpinnerNumberModel(14, 0, Keys.WARN_DAYS_LIMIT, 1);
    private final JSpinner age = new JSpinner(ageModel);
    private final JSpinner warn = new JSpinner(warnModel);
    private final JLabel ageMeaning = new JLabel(" ");
    private final JLabel ageImpact = new JLabel(" ");
    private final JLabel warnMeaning = new JLabel(" ");
    private final JPanel otherRules = new JPanel(new GridBagLayout());
    private final JLabel message = new JLabel(" ");
    private final JButton save = new JButton("Save Settings");
    private final JButton undo = new JButton("Undo Changes");
    private final List<JButton> presetButtons = new ArrayList<>();
    private Map<String, Object> data;
    private int savedAge = -1;
    private int savedWarn = -1;
    private String source = "";

    SettingsPanel(PasswordToolsWindow window) {
        super(window);
        build();
    }

    JButton defaultButton() {
        return save;
    }

    @Override
    protected JComponent content() {
        numbersOnly(age, 5);
        numbersOnly(warn, 4);
        // Room for two lines each, so the window doesn't jump when an explanation wraps.
        Ui.reserveLines(ageMeaning, 1, TEXT_WIDTH);
        Ui.reserveLines(ageImpact, 2, TEXT_WIDTH);
        Ui.reserveLines(warnMeaning, 2, TEXT_WIDTH);
        Ui.reserveLines(message, 3, TEXT_WIDTH);
        JLabel range = new JLabel("(0 = never, up to " + Keys.MAX_AGE_LIMIT + ")");
        range.setForeground(Ui.MUTED);
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;

        panel.add(heading("Password expiry"), c);
        c.gridy++;
        c.insets = new Insets(8, 0, 0, 0);
        panel.add(row(new JLabel("Passwords expire after"), age, new JLabel("days"), range), c);

        JPanel presets = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        presets.setOpaque(false);
        for (int days : PRESETS) {
            JButton b = new JButton(days == 0 ? "Never" : days == 365 ? "1 year" : days + " days");
            b.setMargin(new Insets(2, 8, 2, 8));
            b.setFocusable(false);
            b.addActionListener(e -> age.setValue(days));
            presetButtons.add(b);
            presets.add(b);
            presets.add(javax.swing.Box.createHorizontalStrut(4));
        }
        c.gridy++;
        c.insets = new Insets(6, 0, 0, 0);
        panel.add(presets, c);
        c.gridy++;
        c.insets = new Insets(8, 0, 0, 0);
        panel.add(ageMeaning, c);
        c.gridy++;
        c.insets = new Insets(4, 0, 0, 0);
        panel.add(ageImpact, c);

        c.gridy++;
        c.insets = new Insets(18, 0, 0, 0);
        panel.add(heading("Reminder"), c);
        c.gridy++;
        c.insets = new Insets(8, 0, 0, 0);
        panel.add(row(new JLabel("Remind people"), warn, new JLabel("days before their password expires")), c);
        c.gridy++;
        c.insets = new Insets(6, 0, 0, 0);
        panel.add(warnMeaning, c);

        c.gridy++;
        c.insets = new Insets(14, 0, 0, 0);
        panel.add(new JSeparator(), c);
        c.gridy++;
        c.insets = new Insets(10, 0, 0, 0);
        otherRules.setOpaque(false);
        panel.add(otherRules, c);

        c.gridy++;
        c.weighty = 1;
        panel.add(new JLabel(), c);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        buttons.setOpaque(false);
        buttons.add(undo);
        buttons.add(javax.swing.Box.createHorizontalStrut(6));
        buttons.add(save);
        // The result gets the full width (three lines): saving can report the expiry, accounts and the reminder at once.
        c.gridy++;
        c.weighty = 0;
        c.insets = new Insets(12, 0, 0, 0);
        panel.add(message, c);
        c.gridy++;
        c.insets = new Insets(6, 0, 0, 0);
        panel.add(buttons, c);

        age.addChangeListener(e -> update());
        warn.addChangeListener(e -> update());
        save.addActionListener(e -> save());
        undo.addActionListener(e -> {
            age.setValue(savedAge);
            warn.setValue(savedWarn);
            message.setText(" ");
        });
        update();
        return panel;
    }

    private static JLabel heading(String text) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(Font.BOLD, label.getFont().getSize2D() + 1f));
        return label;
    }

    private static JPanel row(JComponent... parts) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                row.add(javax.swing.Box.createHorizontalStrut(8));
            }
            row.add(parts[i]);
        }
        return row;
    }

    /** Plain numbers (no "3,650"), and the value updates while typing so the explanation follows. */
    private static void numbersOnly(JSpinner spinner, int columns) {
        spinner.setEditor(new JSpinner.NumberEditor(spinner, "0"));
        JFormattedTextField field = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
        field.setColumns(columns);
        if (field.getFormatter() instanceof DefaultFormatter) {
            ((DefaultFormatter) field.getFormatter()).setCommitsOnValidEdit(true);
        }
    }

    private int ageValue() {
        return ((Number) age.getValue()).intValue();
    }

    private int warnValue() {
        return ((Number) warn.getValue()).intValue();
    }

    @Override
    protected void showData(Map<String, Object> result) {
        data = result;
        source = Ui.orBlank(Rpc.text(result, Keys.USER_SOURCE));
        Integer maxAge = Rpc.integer(result, Keys.MAX_AGE);
        Integer warnDays = Rpc.integer(result, Keys.WARN_DAYS);
        boolean editing = savedAge >= 0 && (ageValue() != savedAge || warnValue() != savedWarn);
        savedAge = maxAge == null ? 0 : maxAge;
        savedWarn = warnDays == null ? 14 : warnDays;
        if (!editing) {
            age.setValue(savedAge);
            warn.setValue(savedWarn);
        }
        showOtherRules(result);
        update();
    }

    private void showOtherRules(Map<String, Object> result) {
        otherRules.removeAll();
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        otherRules.add(heading("Other password rules"), c);
        List<String> lines = new ArrayList<>(Ui.rules(result));
        lines.remove(lines.size() - 1); // "Different from your current password" is always true, not a setting
        if (lines.isEmpty()) {
            lines.add("Any password of at least 1 character");
        }
        for (String line : lines) {
            c.gridy++;
            c.insets = new Insets(4, 0, 0, 0);
            otherRules.add(Ui.wrapped("• " + line, TEXT_WIDTH - 20), c);
        }
        c.gridy++;
        c.insets = new Insets(6, 0, 0, 0);
        JLabel hint = Ui.wrapped("Length, kinds of character and reuse are changed on the Gateway: Config, Security, "
                + "Users, Roles, edit '" + source + "', Password Policy.", TEXT_WIDTH);
        hint.setForeground(Ui.MUTED);
        otherRules.add(hint, c);
        otherRules.revalidate();
    }

    /** Explains the chosen values and what saving them would do to existing accounts. */
    private void update() {
        int days = ageValue();
        int remind = warnValue();
        ZoneId zone = ZoneId.systemDefault();
        if (days == 0) {
            ageMeaning.setText(wrap("<b>Passwords never expire.</b> Ignition never asks anyone for a new password."));
        } else {
            long on = Expiry.expiresOn(System.currentTimeMillis(), days, zone);
            ageMeaning.setText(wrap("<b>" + Ui.escape(capitalize(Ui.duration(days))) + ".</b> A password changed today expires on "
                    + Ui.escape(Ui.day(on) + ", " + new java.text.SimpleDateFormat("yyyy").format(new java.util.Date(on))) + "."));
        }
        ageImpact.setText(wrap(Ui.escape(impact(days))));
        ageImpact.setForeground(days != savedAge && savedAge >= 0 ? Ui.AMBER_TEXT : Ui.MUTED);
        if (remind == 0) {
            warnMeaning.setText(wrap(Ui.escape("No reminder: people find out at the sign-in after it expires.")));
        } else if (days > 0 && remind >= days) {
            warnMeaning.setText(wrap(Ui.escape("That's as long as a password lasts, so people are reminded at every sign-in.")));
        } else {
            warnMeaning.setText(wrap(Ui.escape("After signing in, people see a reminder with a Change Now button once their"
                    + " password expires within " + (remind == 1 ? "1 day." : remind + " days."))));
        }
        warnMeaning.setForeground(Ui.MUTED);
        int presetIndex = 0;
        for (JButton b : presetButtons) {
            b.setFont(b.getFont().deriveFont(PRESETS[presetIndex++] == days ? Font.BOLD : Font.PLAIN));
        }
        boolean changed = savedAge >= 0 && (days != savedAge || remind != savedWarn);
        save.setEnabled(changed);
        undo.setEnabled(changed);
        window.packWider();
    }

    private List<String> accountsOlderThan(int days) {
        List<String> names = new ArrayList<>();
        for (Map<String, Object> u : users()) {
            if (Expiry.olderThan(Rpc.number(u, Keys.PASSWORD_DATE), days, ZoneId.systemDefault())) {
                names.add(Rpc.text(u, Keys.USERNAME));
            }
        }
        return names;
    }

    private int accountsWithoutDate() {
        int count = 0;
        for (Map<String, Object> u : users()) {
            if (Rpc.number(u, Keys.PASSWORD_DATE) <= 0) {
                count++;
            }
        }
        return count;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> users() {
        Object list = data == null ? null : data.get(Keys.USERS);
        return list instanceof List ? (List<Map<String, Object>>) list : new ArrayList<>();
    }

    private String impact(int days) {
        if (days == 0) {
            return savedAge > 0 ? "Accounts that would have expired keep working." : " ";
        }
        List<String> older = accountsOlderThan(days);
        int noDate = accountsWithoutDate();
        StringBuilder text = new StringBuilder();
        if (!older.isEmpty()) {
            text.append(older.size() == 1 ? "1 account (" + older.get(0) + ") has a password older than that"
                    : older.size() + " accounts have passwords older than that")
                    .append(days != savedAge ? ": Ignition would ask for a new one at their next sign-in." : ".");
        } else {
            text.append("No account has a password older than that.");
        }
        if (noDate > 0) {
            text.append(' ').append(noDate == 1 ? "1 account has" : noDate + " accounts have")
                    .append(" no password date and won't expire until its clock is started (Users tab).");
        }
        return text.toString();
    }

    private void save() {
        int days = ageValue();
        int remind = warnValue();
        if (days != savedAge) {
            StringBuilder text = new StringBuilder();
            text.append(days == 0 ? "Passwords in '" + source + "' will never expire"
                    : "Passwords in '" + source + "' will expire after " + Ui.days(days))
                    .append(savedAge > 0 ? " (now " + Ui.days(savedAge) + ")." : " (now they never expire).");
            List<String> older = accountsOlderThan(days);
            if (days > 0 && !older.isEmpty()) {
                text.append("\n\n").append(older.size() == 1 ? "1 account has a password" : older.size() + " accounts have passwords")
                        .append(" older than that. Ignition will ask for a new one at their next sign-in:\n")
                        .append(String.join(", ", older.subList(0, Math.min(older.size(), 12))))
                        .append(older.size() > 12 ? ", ..." : "");
            }
            text.append("\n\nThis is Ignition's own Password Max Age setting for the whole user source. Save it?");
            if (JOptionPane.showConfirmDialog(this, text.toString(), "Password Expiry", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.QUESTION_MESSAGE) != JOptionPane.OK_OPTION) {
                return;
            }
        }
        save.setEnabled(false);
        undo.setEnabled(false);
        message.setForeground(Ui.MUTED);
        message.setText("Saving...");
        window.adminCall(sealed -> rpc -> rpc.saveSettings(sealed, days, remind), result -> {
            if (Rpc.ok(result)) {
                savedAge = days;
                savedWarn = remind;
            }
            say(message, result, TEXT_WIDTH);
            update();
        });
    }

    private String wrap(String html) {
        return "<html><div style='width:" + TEXT_WIDTH + "px'>" + html + "</div></html>";
    }

    private static String capitalize(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
