package io.github.bearinmindcat.passwordtools.client;

import io.github.bearinmindcat.passwordtools.common.Keys;
import io.github.bearinmindcat.passwordtools.common.Secret;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.Arrays;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;

/**
 * The signed-in user changes their own password. The window shows the user source's rules; the Gateway checks the
 * current password and the rules again before changing it (and the change restarts the expiry clock).
 */
final class ChangePasswordDialog extends JDialog {
    private static final int TEXT_WIDTH = 330;
    private static ChangePasswordDialog current;

    private final JLabel who = new JLabel("Checking with the Gateway...");
    private final JLabel expiry = new JLabel(" ");
    private final JPasswordField currentField = new JPasswordField(18);
    private final JPasswordField newField = new JPasswordField(18);
    private final JPasswordField confirmField = new JPasswordField(18);
    private final JPanel rules = new JPanel(new GridBagLayout());
    private final JLabel message = new JLabel(" ");
    private final JButton change = new JButton("Change Password");
    private final JButton cancel = new JButton("Cancel");
    private final JButton admin = new JButton("Admin Tools...");
    private Map<String, Object> status;

    static void open() {
        if (current != null && current.isDisplayable()) {
            current.toFront();
            current.currentField.requestFocusInWindow();
            return;
        }
        current = new ChangePasswordDialog(Ui.owner());
        current.setVisible(true);
    }

    private ChangePasswordDialog(Window owner) {
        super(owner, "Change Password", ModalityType.MODELESS);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        Ui.track(this);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(14, 16, 8, 16));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        who.setFont(who.getFont().deriveFont(Font.BOLD));
        form.add(who, c);
        c.gridy++;
        c.insets = new Insets(2, 0, 10, 0);
        form.add(expiry, c);

        c.gridwidth = 1;
        c.insets = new Insets(3, 0, 3, 10);
        c.fill = GridBagConstraints.NONE;
        addRow(form, c, "Current password", currentField);
        addRow(form, c, "New password", newField);
        addRow(form, c, "Confirm new password", confirmField);

        c.gridx = 0;
        c.gridy++;
        c.gridwidth = 2;
        c.insets = new Insets(10, 0, 0, 0);
        c.fill = GridBagConstraints.HORIZONTAL;
        form.add(rules, c);
        c.gridy++;
        c.insets = new Insets(8, 0, 0, 0);
        message.setForeground(Ui.ERROR);
        form.add(message, c);

        JPanel buttons = new JPanel(new BorderLayout());
        buttons.setBorder(BorderFactory.createEmptyBorder(4, 12, 12, 12));
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        admin.setVisible(false);
        left.add(admin);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        right.add(change);
        right.add(cancel);
        buttons.add(left, BorderLayout.WEST);
        buttons.add(right, BorderLayout.EAST);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(form, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(change);

        change.addActionListener(e -> submit());
        cancel.addActionListener(e -> dispose());
        admin.addActionListener(e -> AdminDialog.open(this));
        // Enter goes to the first empty field, or submits once all three are filled.
        currentField.addActionListener(e -> nextOrSubmit());
        newField.addActionListener(e -> nextOrSubmit());
        confirmField.addActionListener(e -> nextOrSubmit());

        setEnabledAll(false);
        showRules(null);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
        load();
    }

    private static void addRow(JPanel form, GridBagConstraints c, String label, JPasswordField field) {
        c.gridy++;
        c.gridx = 0;
        form.add(new JLabel(label), c);
        c.gridx = 1;
        form.add(field, c);
    }

    private void load() {
        Rpc.call(rpc -> rpc.status(), result -> {
            status = result;
            if (!Rpc.ok(result) || !Rpc.flag(result, Keys.SUPPORTED)) {
                who.setText(Rpc.flag(result, Keys.SIGNED_IN)
                        ? "Signed in as " + Rpc.text(result, Keys.USERNAME) : "Can't change the password here");
                showError(Rpc.text(result, Keys.MESSAGE));
                change.setEnabled(false);
                repack();
                return;
            }
            who.setText("Signed in as " + Rpc.text(result, Keys.USERNAME));
            expiry.setText(expiryLine(result));
            showRules(result);
            setEnabledAll(true);
            admin.setVisible(Rpc.flag(result, Keys.ADMIN));
            repack();
            currentField.requestFocusInWindow();
        });
    }

    static String expiryLine(Map<String, Object> status) {
        long date = Rpc.number(status, Keys.PASSWORD_DATE);
        Integer maxAge = Rpc.integer(status, Keys.MAX_AGE);
        String set = date == Keys.FORCED_DATE ? "An admin asked for a new password."
                : date > 0 ? "Password last changed " + Ui.date(date) + "." : "";
        String expires = Ui.expiresIn(status);
        if (!expires.isEmpty()) {
            return (set + " It " + expires + ".").trim();
        }
        if (maxAge != null && maxAge > 0 && date <= 0) {
            return "Your password has no date yet, so it doesn't expire until you change it.";
        }
        return set.isEmpty() ? " " : set;
    }

    private void showRules(Map<String, Object> status) {
        rules.removeAll();
        if (status == null) {
            return;
        }
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.anchor = GridBagConstraints.WEST;
        JLabel heading = new JLabel("The new password needs:");
        rules.add(heading, c);
        for (String line : Ui.rules(status)) {
            c.gridy++;
            c.insets = new Insets(1, 10, 0, 0);
            rules.add(Ui.wrapped("• " + line, TEXT_WIDTH - 20), c);
        }
    }

    private void setEnabledAll(boolean enabled) {
        currentField.setEnabled(enabled);
        newField.setEnabled(enabled);
        confirmField.setEnabled(enabled);
        change.setEnabled(enabled);
    }

    private void showError(String text) {
        message.setForeground(Ui.ERROR);
        message.setText(text == null || text.isEmpty() ? " " : "<html><div style='width:" + TEXT_WIDTH + "px'>" + Ui.escape(text) + "</div></html>");
        repack();
    }

    private void repack() {
        pack();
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
                showError("Type your current password.");
                currentField.requestFocusInWindow();
                return;
            }
            if (nw.length == 0) {
                showError("Type a new password.");
                newField.requestFocusInWindow();
                return;
            }
            if (!Arrays.equals(nw, confirm)) {
                showError("The new password and its confirmation don't match.");
                confirmField.setText("");
                confirmField.requestFocusInWindow();
                return;
            }
            if (Arrays.equals(nw, cur)) {
                showError("The new password must be different from the current one.");
                newField.requestFocusInWindow();
                return;
            }
            String sealedCurrent = Secret.seal(cur);
            String sealedNew = Secret.seal(nw);
            setEnabledAll(false);
            showError(null);
            message.setForeground(getForeground());
            message.setText("Changing...");
            Rpc.call(rpc -> rpc.changeOwn(sealedCurrent, sealedNew), result -> {
                if (Rpc.ok(result)) {
                    currentField.setText("");
                    newField.setText("");
                    confirmField.setText("");
                    dispose();
                    JOptionPane.showMessageDialog(getOwner(), Rpc.text(result, Keys.MESSAGE), "Password Changed",
                            JOptionPane.INFORMATION_MESSAGE);
                    return;
                }
                setEnabledAll(true);
                String text = Rpc.text(result, Keys.MESSAGE);
                showError(text);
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

    @Override
    public void dispose() {
        super.dispose();
        if (current == this) {
            current = null;
        }
    }
}
