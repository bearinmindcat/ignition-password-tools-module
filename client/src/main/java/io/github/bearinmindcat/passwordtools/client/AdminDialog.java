package io.github.bearinmindcat.passwordtools.client;

import io.github.bearinmindcat.passwordtools.common.Keys;
import io.github.bearinmindcat.passwordtools.common.Secret;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import io.github.bearinmindcat.passwordtools.common.PasswordRpc;

/**
 * Admin tools for the project's user source: every user's password date and expiry, plus forcing a new password at
 * the next sign-in, setting a temporary password, and starting the expiry clock for accounts that have no date.
 * Opening it asks for the admin's own password, which the Gateway checks (with the admin role) on every request.
 */
final class AdminDialog extends JDialog {
    private static final String[] COLUMNS = {"User", "Name", "Password set", "Expires"};
    private static AdminDialog current;

    private String adminSealed;
    private final DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(model);
    private final JLabel header = new JLabel(" ");
    private final JLabel message = new JLabel(" ");
    private final JButton force = new JButton("Force New Password at Next Sign-In");
    private final JButton temp = new JButton("Set Temporary Password...");
    private final JButton startClock = new JButton("Start Expiry Clock");
    private final JButton startAll = new JButton("Start Clock for All Without a Date");
    private final JButton refresh = new JButton("Refresh");
    private final JButton close = new JButton("Close");
    private List<Map<String, Object>> users = new ArrayList<>();
    private int noDate;
    private int maxAge;
    private String source = "";
    private String self = "";

    /** Asks for the admin's password, then opens the window once the Gateway accepts it. */
    static void open(Window parent) {
        if (current != null && current.isDisplayable()) {
            current.toFront();
            return;
        }
        Window owner = parent != null ? parent : Ui.owner();
        askPassword(owner, null);
    }

    private static void askPassword(Window owner, String problem) {
        JPasswordField field = new JPasswordField(18);
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.add(new JLabel("Type your own password to open the password admin tools."), BorderLayout.NORTH);
        panel.add(field, BorderLayout.CENTER);
        if (problem != null) {
            JLabel error = Ui.wrapped(problem, 300);
            error.setForeground(Ui.ERROR);
            panel.add(error, BorderLayout.SOUTH);
        }
        JOptionPane pane = new JOptionPane(panel, JOptionPane.PLAIN_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
        JDialog ask = pane.createDialog(owner, "Password Admin Tools");
        ask.addWindowFocusListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowGainedFocus(java.awt.event.WindowEvent e) {
                field.requestFocusInWindow();
            }
        });
        field.addActionListener(e -> pane.setValue(JOptionPane.OK_OPTION));
        ask.setVisible(true);
        ask.dispose();
        char[] typed = field.getPassword();
        field.setText("");
        if (!Integer.valueOf(JOptionPane.OK_OPTION).equals(pane.getValue()) || typed.length == 0) {
            Arrays.fill(typed, '\0');
            return;
        }
        String sealed = Secret.seal(typed);
        Arrays.fill(typed, '\0');
        Rpc.call(rpc -> rpc.users(sealed), result -> {
            if (!Rpc.ok(result)) {
                String text = Rpc.text(result, Keys.MESSAGE);
                if (text != null && text.startsWith("That isn't your current password")) {
                    askPassword(owner, text);
                } else {
                    JOptionPane.showMessageDialog(owner, text, "Password Admin Tools", JOptionPane.WARNING_MESSAGE);
                }
                return;
            }
            current = new AdminDialog(owner, sealed);
            current.show(result);
            current.setVisible(true);
        });
    }

    private AdminDialog(Window owner, String adminSealed) {
        super(owner, "Password Admin Tools", ModalityType.MODELESS);
        this.adminSealed = adminSealed;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        Ui.track(this);

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        int[] widths = {110, 150, 120, 210};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(600, 260));

        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setBorder(BorderFactory.createEmptyBorder(12, 12, 6, 12));
        top.add(header, BorderLayout.NORTH);

        JPanel actions = new JPanel(new GridLayout(0, 1, 0, 6));
        actions.add(force);
        actions.add(temp);
        actions.add(startClock);
        actions.add(startAll);
        JPanel side = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.NORTH;
        c.weighty = 1;
        c.insets = new Insets(0, 10, 0, 0);
        side.add(actions, c);

        JPanel middle = new JPanel(new BorderLayout());
        middle.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
        middle.add(scroll, BorderLayout.CENTER);
        middle.add(side, BorderLayout.EAST);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBorder(BorderFactory.createEmptyBorder(8, 12, 12, 12));
        bottom.add(message, BorderLayout.CENTER);
        JPanel closeRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        closeRow.add(refresh);
        closeRow.add(close);
        bottom.add(closeRow, BorderLayout.EAST);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(top, BorderLayout.NORTH);
        getContentPane().add(middle, BorderLayout.CENTER);
        getContentPane().add(bottom, BorderLayout.SOUTH);

        force.addActionListener(e -> forceSelected());
        temp.addActionListener(e -> tempForSelected());
        startClock.addActionListener(e -> startClockSelected());
        startAll.addActionListener(e -> startClockAll());
        refresh.addActionListener(e -> reload(null));
        close.addActionListener(e -> dispose());

        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(owner);
    }

    private void show(Map<String, Object> result) {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> list = (List<Map<String, Object>>) result.get(Keys.USERS);
        users = list == null ? new ArrayList<>() : list;
        Integer age = Rpc.integer(result, Keys.MAX_AGE);
        maxAge = age == null ? 0 : age;
        source = Rpc.text(result, Keys.USER_SOURCE);
        self = Rpc.text(result, Keys.USERNAME);
        String policy = maxAge > 0
                ? "Passwords expire after " + maxAge + " days."
                : "Password Max Age is off, so passwords never expire. Turn it on in Gateway Config, Security,"
                + " Users, Roles, edit '" + source + "', Password Policy.";
        header.setText("<html><div style='width:560px'><b>User source '" + Ui.escape(source) + "'</b>. " + Ui.escape(policy)
                + "</div></html>");
        String selected = selectedUser();
        model.setRowCount(0);
        noDate = 0;
        for (Map<String, Object> u : users) {
            long date = Rpc.number(u, Keys.PASSWORD_DATE);
            if (date <= 0) {
                noDate++;
            }
            model.addRow(new Object[] {Rpc.text(u, Keys.USERNAME), Rpc.text(u, Keys.NAME), setText(date), expiresText(u, date)});
        }
        startAll.setText("Start Clock for All Without a Date (" + noDate + ")");
        for (int row = 0; row < model.getRowCount(); row++) {
            if (model.getValueAt(row, 0).equals(selected)) {
                table.setRowSelectionInterval(row, row);
            }
        }
        updateButtons();
    }

    private static String setText(long date) {
        if (date == Keys.FORCED_DATE) {
            return "Change required";
        }
        return date > 0 ? Ui.date(date) : "No date";
    }

    private String expiresText(Map<String, Object> u, long date) {
        if (Rpc.flag(u, Keys.FORCED)) {
            return maxAge > 0 ? "At next sign-in" : "Never (Max Age is off)";
        }
        Integer daysLeft = Rpc.integer(u, Keys.DAYS_LEFT);
        if (daysLeft == null) {
            return maxAge > 0 && date <= 0 ? "Never (no date yet)" : "Never";
        }
        long on = Rpc.number(u, Keys.EXPIRES_ON);
        if (daysLeft <= 0) {
            return "Expired " + Ui.date(on);
        }
        return Ui.date(on) + (daysLeft == 1 ? " (tomorrow)" : " (in " + daysLeft + " days)");
    }

    private String selectedUser() {
        int row = table.getSelectedRow();
        return row < 0 ? null : (String) model.getValueAt(row, 0);
    }

    private Map<String, Object> selected() {
        String name = selectedUser();
        for (Map<String, Object> u : users) {
            if (name != null && name.equals(u.get(Keys.USERNAME))) {
                return u;
            }
        }
        return null;
    }

    private void updateButtons() {
        Map<String, Object> u = selected();
        boolean any = u != null;
        force.setEnabled(any && maxAge > 0);
        force.setToolTipText(maxAge > 0 ? null : "Password Max Age is off, so Ignition never asks for a new password.");
        temp.setEnabled(any && !self.equalsIgnoreCase(String.valueOf(u == null ? "" : u.get(Keys.USERNAME))));
        startClock.setEnabled(any && Rpc.number(u, Keys.PASSWORD_DATE) <= 0);
        startAll.setEnabled(noDate > 0);
    }

    private void setBusy(boolean busy) {
        force.setEnabled(!busy);
        temp.setEnabled(!busy);
        startClock.setEnabled(!busy);
        startAll.setEnabled(!busy);
        refresh.setEnabled(!busy);
        if (!busy) {
            updateButtons();
        }
    }

    private void say(Map<String, Object> result) {
        boolean ok = Rpc.ok(result);
        message.setForeground(ok ? Ui.OK : Ui.ERROR);
        String text = Rpc.text(result, Keys.MESSAGE);
        message.setText(text == null ? " " : "<html><div style='width:380px'>" + Ui.escape(text) + "</div></html>");
    }

    private void reload(Map<String, Object> after) {
        setBusy(true);
        String sealed = adminSealed;
        Rpc.call(rpc -> rpc.users(sealed), result -> {
            setBusy(false);
            if (Rpc.ok(result)) {
                show(result);
                if (after != null) {
                    say(after);
                } else {
                    message.setText(" ");
                }
            } else {
                say(result);
            }
            pack();
        });
    }

    private void run(Function<PasswordRpc, Map<String, Object>> call) {
        setBusy(true);
        Rpc.call(call, result -> {
            setBusy(false);
            say(result);
            reload(result);
        });
    }

    private boolean confirm(String text, String title) {
        return JOptionPane.showConfirmDialog(this, text, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION;
    }

    private void forceSelected() {
        String user = selectedUser();
        if (user == null || !confirm("Make " + user + " pick a new password the next time they sign in?\n\n"
                + "At that sign-in Ignition treats their current password as expired and opens its Update Password"
                + "\npage in their web browser. If they're signed in now, they stay signed in until then.",
                "Force New Password")) {
            return;
        }
        String sealed = adminSealed;
        run(rpc -> rpc.admin(sealed, Keys.ACTION_FORCE, user, null));
    }

    private void tempForSelected() {
        String user = selectedUser();
        if (user == null) {
            return;
        }
        JPasswordField first = new JPasswordField(18);
        JPasswordField second = new JPasswordField(18);
        Ui.focusOnShow(first);
        first.addActionListener(e -> second.requestFocusInWindow());
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 8, 0);
        panel.add(Ui.wrapped("Give " + user + " this password to sign in with once."
                + (maxAge > 0 ? " Ignition then makes them pick their own." : " (Password Max Age is off, so they won't be asked to change it.)"), 320), c);
        c.gridwidth = 1;
        c.insets = new Insets(2, 0, 2, 8);
        c.gridy++;
        panel.add(new JLabel("Temporary password"), c);
        c.gridx = 1;
        panel.add(first, c);
        c.gridx = 0;
        c.gridy++;
        panel.add(new JLabel("Confirm"), c);
        c.gridx = 1;
        panel.add(second, c);
        int answer = JOptionPane.showConfirmDialog(this, panel, "Temporary Password for " + user,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        char[] a = first.getPassword();
        char[] b = second.getPassword();
        first.setText("");
        second.setText("");
        try {
            if (answer != JOptionPane.OK_OPTION) {
                return;
            }
            if (a.length == 0 || !Arrays.equals(a, b)) {
                say(Map.of(Keys.OK, false, Keys.MESSAGE, a.length == 0 ? "Type a temporary password."
                        : "The temporary password and its confirmation don't match."));
                return;
            }
            String sealedTemp = Secret.seal(a);
            String sealed = adminSealed;
            run(rpc -> rpc.admin(sealed, Keys.ACTION_TEMP_PASSWORD, user, sealedTemp));
        } finally {
            Arrays.fill(a, '\0');
            Arrays.fill(b, '\0');
        }
    }

    private void startClockSelected() {
        String user = selectedUser();
        if (user == null || !confirm("Start the expiry clock for " + user + " today?"
                + (maxAge > 0 ? "\n\nTheir current password will last " + maxAge + " days from today." : ""), "Start Expiry Clock")) {
            return;
        }
        String sealed = adminSealed;
        run(rpc -> rpc.admin(sealed, Keys.ACTION_START_CLOCK, user, null));
    }

    private void startClockAll() {
        if (!confirm("Start the expiry clock today for every account that has no password date?"
                + (maxAge > 0 ? "\n\nTheir current passwords will last " + maxAge + " days from today." : ""), "Start Expiry Clock")) {
            return;
        }
        String sealed = adminSealed;
        run(rpc -> rpc.admin(sealed, Keys.ACTION_START_CLOCK_ALL, null, null));
    }

    @Override
    public void dispose() {
        adminSealed = null;
        super.dispose();
        if (current == this) {
            current = null;
        }
    }
}
