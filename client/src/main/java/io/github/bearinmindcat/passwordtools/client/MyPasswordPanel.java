package io.github.bearinmindcat.passwordtools.client;

import io.github.bearinmindcat.passwordtools.common.Keys;
import io.github.bearinmindcat.passwordtools.common.Secret;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Arrays;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;

/**
 * The My Password tab: the signed-in user changes their own password. The rules come from the user source's
 * Password Policy; the Gateway checks the current password and the rules again before changing it, and the change
 * restarts the expiry clock.
 */
final class MyPasswordPanel extends JPanel {
    private static final int RULES_WIDTH = 210;
    private static final int MESSAGE_WIDTH = 330;

    private final PasswordToolsWindow window;
    private final JPasswordField currentField = new JPasswordField(16);
    private final JPasswordField newField = new JPasswordField(16);
    private final JPasswordField confirmField = new JPasswordField(16);
    private final JPanel rules = new JPanel(new GridBagLayout());
    private final JLabel message = new JLabel(" ");
    private final JButton change = new JButton("Change Password");

    MyPasswordPanel(PasswordToolsWindow window) {
        super(new BorderLayout(0, 10));
        this.window = window;
        setBorder(BorderFactory.createEmptyBorder(14, 14, 12, 14));

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(4, 0, 4, 10);
        addRow(form, c, 0, "Current password", currentField);
        addRow(form, c, 1, "New password", newField);
        addRow(form, c, 2, "Confirm new password", confirmField);
        c.gridx = 0;
        c.gridy = 3;
        c.weighty = 1;
        form.add(new JLabel(), c);

        rules.setOpaque(true);
        rules.setBackground(Ui.PANEL);
        rules.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Ui.LINE), BorderFactory.createEmptyBorder(8, 10, 8, 10)));

        // The rules box keeps its own height when an admin's taller tabs make this one tall.
        JPanel rulesHolder = new JPanel(new BorderLayout());
        rulesHolder.setOpaque(false);
        rulesHolder.add(rules, BorderLayout.NORTH);
        JPanel body = new JPanel(new BorderLayout(18, 0));
        body.setOpaque(false);
        body.add(form, BorderLayout.CENTER);
        body.add(rulesHolder, BorderLayout.EAST);

        JPanel bottom = new JPanel(new BorderLayout(12, 0));
        bottom.setOpaque(false);
        Ui.reserveLines(message, 2, MESSAGE_WIDTH);
        bottom.add(message, BorderLayout.CENTER);
        JPanel changeHolder = new JPanel(new BorderLayout());
        changeHolder.setOpaque(false);
        changeHolder.add(change, BorderLayout.NORTH);
        bottom.add(changeHolder, BorderLayout.EAST);

        // Stacked at the top: an admin's taller tabs leave the spare room below, not between the fields and the button.
        JPanel stack = new JPanel(new BorderLayout(0, 10));
        stack.setOpaque(false);
        stack.add(body, BorderLayout.CENTER);
        stack.add(bottom, BorderLayout.SOUTH);
        add(stack, BorderLayout.NORTH);

        change.addActionListener(e -> submit());
        // Enter goes to the first empty field, or changes the password once all three are filled.
        currentField.addActionListener(e -> nextOrSubmit());
        newField.addActionListener(e -> nextOrSubmit());
        confirmField.addActionListener(e -> nextOrSubmit());
        setFieldsEnabled(false);
        showRules(null);
    }

    private static void addRow(JPanel form, GridBagConstraints c, int row, String label, JPasswordField field) {
        c.gridy = row;
        c.gridx = 0;
        form.add(new JLabel(label), c);
        c.gridx = 1;
        form.add(field, c);
    }

    JButton defaultButton() {
        return change;
    }

    void focusFirst() {
        for (JPasswordField field : new JPasswordField[] {currentField, newField, confirmField}) {
            if (field.isEnabled() && field.getDocument().getLength() == 0) {
                field.requestFocusInWindow();
                return;
            }
        }
    }

    void show(Map<String, Object> status) {
        boolean usable = Rpc.ok(status) && Rpc.flag(status, Keys.SUPPORTED);
        setFieldsEnabled(usable);
        showRules(usable ? status : null);
        if (!usable) {
            say(false, Rpc.text(status, Keys.MESSAGE));
        }
    }

    private void showRules(Map<String, Object> status) {
        rules.removeAll();
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.anchor = GridBagConstraints.NORTHWEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        JLabel heading = new JLabel("The new password needs");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD));
        rules.add(heading, c);
        if (status != null) {
            for (String line : Ui.rules(status)) {
                c.gridy++;
                c.insets = new Insets(4, 0, 0, 0);
                rules.add(Ui.wrapped("• " + line, RULES_WIDTH), c);
            }
        }
        c.gridy++;
        c.weighty = 1;
        rules.add(new JLabel(), c);
        rules.revalidate();
        rules.repaint();
    }

    private void setFieldsEnabled(boolean enabled) {
        currentField.setEnabled(enabled);
        newField.setEnabled(enabled);
        confirmField.setEnabled(enabled);
        change.setEnabled(enabled);
    }

    void say(boolean ok, String text) {
        message.setForeground(ok ? Ui.OK : Ui.ERROR);
        message.setText(text == null || text.isEmpty() ? " "
                : "<html><div style='width:" + MESSAGE_WIDTH + "px'>" + Ui.escape(text) + "</div></html>");
        window.packWider();
    }

    void clear() {
        currentField.setText("");
        newField.setText("");
        confirmField.setText("");
    }

    private void nextOrSubmit() {
        for (JPasswordField field : new JPasswordField[] {currentField, newField, confirmField}) {
            if (field.getDocument().getLength() == 0) {
                field.requestFocusInWindow();
                return;
            }
        }
        submit();
    }

    private void submit() {
        if (!change.isEnabled()) {
            return;
        }
        char[] cur = currentField.getPassword();
        char[] nw = newField.getPassword();
        char[] confirm = confirmField.getPassword();
        try {
            if (cur.length == 0) {
                say(false, "Type your current password.");
                currentField.requestFocusInWindow();
                return;
            }
            if (nw.length == 0) {
                say(false, "Type a new password.");
                newField.requestFocusInWindow();
                return;
            }
            if (!Arrays.equals(nw, confirm)) {
                say(false, "The new password and its confirmation don't match.");
                confirmField.setText("");
                confirmField.requestFocusInWindow();
                return;
            }
            if (Arrays.equals(nw, cur)) {
                say(false, "The new password must be different from the current one.");
                newField.requestFocusInWindow();
                return;
            }
            String sealedCurrent = Secret.seal(cur);
            String sealedNew = Secret.seal(nw);
            setFieldsEnabled(false);
            message.setForeground(Ui.MUTED);
            message.setText("Changing...");
            Rpc.call(rpc -> rpc.changeOwn(sealedCurrent, sealedNew), result -> {
                setFieldsEnabled(true);
                String text = Rpc.text(result, Keys.MESSAGE);
                if (Rpc.ok(result)) {
                    clear();
                    say(true, text);
                    window.refreshStatus();
                    return;
                }
                say(false, text);
                if (text != null && text.startsWith("That isn't your current password")) {
                    currentField.setText("");
                    currentField.requestFocusInWindow();
                } else if (text != null && text.startsWith("Too many")) {
                    currentField.setText("");
                } else {
                    newField.selectAll();
                    newField.requestFocusInWindow();
                }
            });
        } finally {
            Arrays.fill(cur, '\0');
            Arrays.fill(nw, '\0');
            Arrays.fill(confirm, '\0');
        }
    }
}
