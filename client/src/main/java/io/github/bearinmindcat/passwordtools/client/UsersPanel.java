package io.github.bearinmindcat.passwordtools.client;

import io.github.bearinmindcat.passwordtools.common.Keys;
import io.github.bearinmindcat.passwordtools.common.Secret;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * The Users tab (admins): every account's password date and expiry, plus forcing a new password at the next sign-in,
 * setting a temporary password, and starting the expiry clock for accounts that have no date.
 */
final class UsersPanel extends AdminTabPanel {
    private static final String[] COLUMNS = {"User", "Name", "Password set", "Expires"};
    private static final int TEXT_WIDTH = 600;

    private final DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(model);
    private final JLabel header = new JLabel(" ");
    private final JLabel message = new JLabel(" ");
    private final JButton force = new JButton("Force New Password");
    private final JButton temp = new JButton("Temporary Password...");
    private final JButton startClock = new JButton("Start Clock");
    private final JButton startAll = new JButton("Start Clock for All");
    private final JButton refresh = new JButton("Refresh");
    private List<Map<String, Object>> users = new ArrayList<>();
    private int noDate;
    private int maxAge;
    private String self = "";
    private boolean busy;

    UsersPanel(PasswordToolsWindow window) {
        super(window);
        build();
    }

    @Override
    protected JComponent content() {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        int[] widths = {110, 150, 120, 220};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(TEXT_WIDTH, 220));

        force.setToolTipText("At their next sign-in Ignition treats the password as expired and asks for a new one.");
        temp.setToolTipText("For someone who forgot their password: they sign in with it once, then pick their own.");
        startClock.setToolTipText("Gives an account with no password date today's date, so the expiry applies to it.");
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        actions.setOpaque(false);
        for (JButton b : new JButton[] {force, temp, startClock, startAll}) {
            actions.add(b);
            actions.add(javax.swing.Box.createHorizontalStrut(6));
        }
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.setOpaque(false);
        buttons.add(actions, BorderLayout.WEST);
        buttons.add(refresh, BorderLayout.EAST);

        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        panel.add(header, c);
        c.gridy++;
        c.insets = new Insets(8, 0, 0, 0);
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;
        panel.add(scroll, c);
        c.gridy++;
        c.weighty = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(buttons, c);
        c.gridy++;
        c.insets = new Insets(10, 0, 0, 0);
        Ui.reserveLines(message, 2, TEXT_WIDTH);
        panel.add(message, c);

        force.addActionListener(e -> forceSelected());
        temp.addActionListener(e -> tempForSelected());
        startClock.addActionListener(e -> startClockSelected());
        startAll.addActionListener(e -> startClockAll());
        refresh.addActionListener(e -> {
            setBusy(true);
            window.reloadAdmin(result -> {
                setBusy(false);
                say(message, Rpc.ok(result) ? Map.of(Keys.OK, true, Keys.MESSAGE, "") : result, TEXT_WIDTH);
            });
        });
        return panel;
    }

    @Override
    protected void showData(Map<String, Object> result) {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> list = (List<Map<String, Object>>) result.get(Keys.USERS);
        users = list == null ? new ArrayList<>() : list;
        Integer age = Rpc.integer(result, Keys.MAX_AGE);
        maxAge = age == null ? 0 : age;
        self = Ui.orBlank(Rpc.text(result, Keys.USERNAME));
        header.setText("<html><div style='width:" + TEXT_WIDTH + "px'>" + users.size()
                + (users.size() == 1 ? " account" : " accounts") + " in user source <b>" + Ui.escape(Rpc.text(result, Keys.USER_SOURCE))
                + "</b>. " + Ui.escape(maxAge > 0 ? "Passwords expire after " + Ui.duration(maxAge) + "."
                : "Passwords never expire (set an expiry in the Settings tab).") + "</div></html>");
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
        startAll.setText("Start Clock for All (" + noDate + ")");
        startAll.setToolTipText("Gives every account that has no password date (" + noDate + ") today's date.");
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
            return maxAge > 0 ? "At next sign-in" : "Never (no expiry set)";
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
        if (busy) {
            return;
        }
        Map<String, Object> u = selected();
        boolean any = u != null;
        force.setEnabled(any && maxAge > 0);
        force.setToolTipText(maxAge > 0 ? "At their next sign-in Ignition treats the password as expired and asks for a new one."
                : "Passwords never expire, so Ignition never asks for a new one. Set an expiry in the Settings tab first.");
        temp.setEnabled(any && !self.equalsIgnoreCase(String.valueOf(u == null ? "" : u.get(Keys.USERNAME))));
        startClock.setEnabled(any && Rpc.number(u, Keys.PASSWORD_DATE) <= 0);
        startAll.setEnabled(noDate > 0);
        refresh.setEnabled(true);
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        if (busy) {
            for (JButton b : new JButton[] {force, temp, startClock, startAll, refresh}) {
                b.setEnabled(false);
            }
        } else {
            updateButtons();
        }
    }

    private void run(String action, String user, String sealedTemp) {
        setBusy(true);
        window.adminCall(sealed -> rpc -> rpc.admin(sealed, action, user, sealedTemp), result -> {
            setBusy(false);
            say(message, result, TEXT_WIDTH);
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
        run(Keys.ACTION_FORCE, user, null);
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
                + (maxAge > 0 ? " Ignition then makes them pick their own." : " (Passwords never expire, so they won't be asked to change it.)"), 320), c);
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
                say(message, Map.of(Keys.OK, false, Keys.MESSAGE, a.length == 0 ? "Type a temporary password."
                        : "The temporary password and its confirmation don't match."), TEXT_WIDTH);
                return;
            }
            run(Keys.ACTION_TEMP_PASSWORD, user, Secret.seal(a));
        } finally {
            Arrays.fill(a, '\0');
            Arrays.fill(b, '\0');
        }
    }

    private void startClockSelected() {
        String user = selectedUser();
        if (user == null || !confirm("Start the expiry clock for " + user + " today?"
                + (maxAge > 0 ? "\n\nTheir current password will last " + Ui.duration(maxAge) + " from today." : ""), "Start Expiry Clock")) {
            return;
        }
        run(Keys.ACTION_START_CLOCK, user, null);
    }

    private void startClockAll() {
        if (!confirm("Start the expiry clock today for every account that has no password date (" + noDate + ")?"
                + (maxAge > 0 ? "\n\nTheir current passwords will last " + Ui.duration(maxAge) + " from today." : ""), "Start Expiry Clock")) {
            return;
        }
        run(Keys.ACTION_START_CLOCK_ALL, null, null);
    }
}
