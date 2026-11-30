package io.github.bearinmindcat.passwordtools.client;

import io.github.bearinmindcat.passwordtools.common.Keys;
import io.github.bearinmindcat.passwordtools.common.PasswordRpc;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

/**
 * The Password Tools window (Ctrl+/), for everyone signed in: who you are and when your password expires, the
 * My Password tab to change it, and for admin roles the Users and Settings tabs. The admin tabs ask for the admin's
 * password once per window; the Gateway checks the role and that password again on every admin request.
 */
final class PasswordToolsWindow extends JDialog {
    enum Tab { MY_PASSWORD, USERS, SETTINGS }

    private static PasswordToolsWindow current;

    private final JLabel title = new JLabel("Password Tools");
    private final JLabel subtitle = new JLabel("Checking with the Gateway...");
    private final StatusCard card = new StatusCard();
    private final JTabbedPane tabs = new JTabbedPane();
    private final MyPasswordPanel mine = new MyPasswordPanel(this);
    private UsersPanel users;
    private SettingsPanel settings;
    private Map<String, Object> status;
    private Tab wanted;
    private boolean firstStatus = true;

    /** The admin's own password (sealed), kept only while this window is open. */
    private String adminSealed;
    private Map<String, Object> adminData;
    private final List<Consumer<Map<String, Object>>> adminListeners = new ArrayList<>();

    /** Opens the window (or brings it forward) on {@code tab}; null keeps the tab it's on. */
    static void open(Tab tab) {
        if (current != null && current.isDisplayable()) {
            if (tab != null) {
                current.select(tab);
            }
            current.toFront();
            current.mine.focusFirst();
            return;
        }
        current = new PasswordToolsWindow(Ui.owner(), tab == null ? Tab.MY_PASSWORD : tab);
        current.setVisible(true);
    }

    private PasswordToolsWindow(Window owner, Tab tab) {
        super(owner, "Password Tools", ModalityType.MODELESS);
        this.wanted = tab;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        Ui.track(this);

        title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + 5f));
        subtitle.setForeground(Ui.MUTED);
        JPanel names = new JPanel(new BorderLayout(0, 2));
        names.setOpaque(false);
        names.add(title, BorderLayout.NORTH);
        names.add(subtitle, BorderLayout.CENTER);

        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.setBorder(BorderFactory.createEmptyBorder(14, 16, 10, 16));
        top.add(names, BorderLayout.NORTH);
        top.add(card, BorderLayout.CENTER);

        tabs.addTab("My Password", mine);
        JPanel middle = new JPanel(new BorderLayout());
        middle.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
        middle.add(tabs, BorderLayout.CENTER);

        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        bottom.setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));
        bottom.add(close);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(top, BorderLayout.NORTH);
        getContentPane().add(middle, BorderLayout.CENTER);
        getContentPane().add(bottom, BorderLayout.SOUTH);
        tabs.addChangeListener(e -> tabChanged());

        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(owner);
        refreshStatus();
    }

    /** Asks the Gateway for the signed-in user's status again and shows it everywhere. */
    void refreshStatus() {
        Rpc.call(PasswordRpc::status, this::showStatus);
    }

    private void showStatus(Map<String, Object> result) {
        status = result;
        boolean signedIn = Rpc.flag(result, Keys.SIGNED_IN);
        String user = Rpc.text(result, Keys.USERNAME);
        String source = Rpc.text(result, Keys.USER_SOURCE);
        title.setText(signedIn && user != null ? user : "Password Tools");
        subtitle.setText(signedIn && source != null ? "User source " + source : Ui.orBlank(Rpc.text(result, Keys.MESSAGE)));
        card.show(result);
        mine.show(result);
        boolean admin = Rpc.ok(result) && Rpc.flag(result, Keys.SUPPORTED) && Rpc.flag(result, Keys.ADMIN);
        if (admin && users == null) {
            users = new UsersPanel(this);
            settings = new SettingsPanel(this);
            tabs.addTab("Users", users);
            tabs.addTab("Settings", settings);
        }
        if (wanted != null) {
            Tab tab = wanted;
            wanted = null;
            if (tab != Tab.MY_PASSWORD && !admin && Rpc.ok(result)) {
                mine.say(false, "Only users with an admin role can open the admin tools.");
            }
            select(tab);
        }
        packWider();
        if (firstStatus) {
            // The admin tabs make the window bigger right after it opens: center it again.
            firstStatus = false;
            setLocationRelativeTo(getOwner());
        }
        if (tabs.getSelectedComponent() == mine) {
            mine.focusFirst();
        }
    }

    Map<String, Object> status() {
        return status;
    }

    private void select(Tab tab) {
        if (tab == Tab.USERS && users != null) {
            tabs.setSelectedComponent(users);
        } else if (tab == Tab.SETTINGS && settings != null) {
            tabs.setSelectedComponent(settings);
        } else {
            tabs.setSelectedComponent(mine);
        }
        tabChanged();
    }

    private void tabChanged() {
        Object tab = tabs.getSelectedComponent();
        getRootPane().setDefaultButton(tab == mine ? mine.defaultButton() : tab == settings && settings != null
                ? settings.defaultButton() : null);
        if (tab == users || tab == settings) {
            ((AdminTab) tab).shown();
        }
    }

    /** Grows the window when a tab needs more room (never shrinks it under the user), keeping it on the screen. */
    void packWider() {
        java.awt.Dimension before = getSize();
        java.awt.Dimension wants = getPreferredSize();
        if (wants.width <= before.width && wants.height <= before.height) {
            return;
        }
        setSize(Math.max(before.width, wants.width), Math.max(before.height, wants.height));
        java.awt.GraphicsConfiguration gc = getGraphicsConfiguration();
        if (gc == null) {
            return;
        }
        java.awt.Rectangle screen = gc.getBounds();
        java.awt.Insets insets = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(gc);
        java.awt.Rectangle usable = new java.awt.Rectangle(screen.x + insets.left, screen.y + insets.top,
                screen.width - insets.left - insets.right, screen.height - insets.top - insets.bottom);
        java.awt.Rectangle r = getBounds();
        r.width = Math.min(r.width, usable.width);
        r.height = Math.min(r.height, usable.height);
        r.x = Math.max(usable.x, Math.min(r.x, usable.x + usable.width - r.width));
        r.y = Math.max(usable.y, Math.min(r.y, usable.y + usable.height - r.height));
        setBounds(r);
    }

    // ---- admin ----------------------------------------------------------------------------------------------

    boolean unlocked() {
        return adminSealed != null;
    }

    Map<String, Object> adminData() {
        return adminData;
    }

    void onAdminData(Consumer<Map<String, Object>> listener) {
        adminListeners.add(listener);
    }

    /** Checks the admin's password by loading the user list; {@code done} gets the Gateway's answer. */
    void unlock(String sealed, Consumer<Map<String, Object>> done) {
        Rpc.call(rpc -> rpc.users(sealed), result -> {
            if (Rpc.ok(result)) {
                adminSealed = sealed;
                publish(result);
            }
            done.accept(result);
        });
    }

    /** Loads the user list again (after a change); {@code done} gets the answer. */
    void reloadAdmin(Consumer<Map<String, Object>> done) {
        String sealed = adminSealed;
        if (sealed == null) {
            return;
        }
        Rpc.call(rpc -> rpc.users(sealed), result -> {
            if (Rpc.ok(result)) {
                publish(result);
            }
            if (done != null) {
                done.accept(result);
            }
        });
    }

    /** Runs an admin request with the admin's password, then reloads the user list and the status card. */
    void adminCall(Function<String, Function<PasswordRpc, Map<String, Object>>> call, Consumer<Map<String, Object>> done) {
        String sealed = adminSealed;
        if (sealed == null) {
            return;
        }
        Rpc.call(call.apply(sealed), result -> {
            done.accept(result);
            reloadAdmin(null);
            refreshStatus();
        });
    }

    private void publish(Map<String, Object> result) {
        adminData = result;
        for (Consumer<Map<String, Object>> listener : adminListeners) {
            listener.accept(result);
        }
        packWider();
    }

    @Override
    public void dispose() {
        adminSealed = null;
        adminData = null;
        mine.clear();
        super.dispose();
        if (current == this) {
            current = null;
        }
    }

    /** The two admin tabs: they show a password prompt until the window is unlocked. */
    interface AdminTab {
        void shown();
    }
}
