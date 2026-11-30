package io.github.bearinmindcat.passwordtools.client;

import io.github.bearinmindcat.passwordtools.common.Keys;
import io.github.bearinmindcat.passwordtools.common.Secret;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Arrays;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;

/**
 * An admin tab: a password prompt until the admin unlocks the window (from either admin tab), then the tab's content.
 * Unlocking loads the user list, which the Gateway only gives an admin role whose password matches.
 */
abstract class AdminTabPanel extends JPanel implements PasswordToolsWindow.AdminTab {
    private static final String LOCKED = "locked";
    private static final String CONTENT = "content";

    protected final PasswordToolsWindow window;
    private final CardLayout cards = new CardLayout();
    private final JPasswordField password = new JPasswordField(16);
    private final JButton unlock = new JButton("Unlock");
    private final JLabel problem = new JLabel(" ");

    AdminTabPanel(PasswordToolsWindow window) {
        this.window = window;
        setLayout(cards);
        add(lockCard(), LOCKED);
    }

    /** Called at the end of the subclass's constructor, once its fields exist. */
    protected final void build() {
        JPanel content = new JPanel(new BorderLayout());
        content.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        content.add(content(), BorderLayout.CENTER);
        add(content, CONTENT);
        cards.show(this, LOCKED);
        window.onAdminData(data -> {
            cards.show(this, CONTENT);
            showData(data);
        });
    }

    /** The tab's content, shown once the window is unlocked. */
    protected abstract JComponent content();

    /** New data from the Gateway: the user list and the policy. */
    protected abstract void showData(Map<String, Object> data);

    private JPanel lockCard() {
        JPanel box = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        JLabel heading = new JLabel("Admin tools");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, heading.getFont().getSize2D() + 1f));
        box.add(heading, c);
        c.gridy++;
        c.insets = new Insets(4, 0, 10, 0);
        box.add(Ui.wrapped("Type your own password again to see every account and change the password settings.", 330), c);
        c.gridy++;
        c.gridwidth = 1;
        c.insets = new Insets(0, 0, 0, 8);
        box.add(password, c);
        c.gridx = 1;
        c.insets = new Insets(0, 0, 0, 0);
        box.add(unlock, c);
        c.gridx = 0;
        c.gridy++;
        c.gridwidth = 2;
        c.insets = new Insets(8, 0, 0, 0);
        problem.setForeground(Ui.ERROR);
        box.add(problem, c);

        password.addActionListener(e -> tryUnlock());
        unlock.addActionListener(e -> tryUnlock());

        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        outer.add(box);
        return outer;
    }

    @Override
    public void shown() {
        if (window.unlocked()) {
            cards.show(this, CONTENT);
            Map<String, Object> data = window.adminData();
            if (data != null) {
                showData(data);
            }
        } else {
            cards.show(this, LOCKED);
            password.requestFocusInWindow();
        }
    }

    private void tryUnlock() {
        char[] typed = password.getPassword();
        password.setText("");
        if (typed.length == 0) {
            problem.setText("Type your password.");
            password.requestFocusInWindow();
            return;
        }
        String sealed = Secret.seal(typed);
        Arrays.fill(typed, '\0');
        unlock.setEnabled(false);
        password.setEnabled(false);
        problem.setForeground(Ui.MUTED);
        problem.setText("Checking...");
        window.unlock(sealed, result -> {
            unlock.setEnabled(true);
            password.setEnabled(true);
            if (Rpc.ok(result)) {
                problem.setText(" ");
                return;
            }
            problem.setForeground(Ui.ERROR);
            problem.setText("<html><div style='width:330px'>" + Ui.escape(Rpc.text(result, Keys.MESSAGE)) + "</div></html>");
            password.requestFocusInWindow();
        });
    }

    /** A message line under the content: green when it worked, red when it didn't. */
    protected static void say(JLabel label, Map<String, Object> result, int width) {
        boolean ok = Rpc.ok(result);
        label.setForeground(ok ? Ui.OK : Ui.ERROR);
        String text = Rpc.text(result, Keys.MESSAGE);
        label.setText(text == null || text.isEmpty() ? " " : "<html><div style='width:" + width + "px'>" + Ui.escape(text) + "</div></html>");
    }
}
