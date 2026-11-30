package io.github.bearinmindcat.passwordtools.client;

import com.inductiveautomation.ignition.common.BundleUtil;
import com.inductiveautomation.ignition.common.script.ScriptManager;
import com.inductiveautomation.ignition.common.script.hints.PropertiesFileDocProvider;
import com.inductiveautomation.ignition.common.script.hints.ScriptFunction;
import javax.swing.SwingUtilities;

/**
 * The {@code system.passwordtools} scripting functions, available in Vision clients. A button or a client menu item
 * (Project Properties, Vision, Menu Bar) can call {@code system.passwordtools.openChangeWindow()}.
 */
public final class PasswordScripts {

    private static final String BUNDLE = "PasswordScripts";

    private PasswordScripts() {
    }

    public static void register(ScriptManager manager) {
        BundleUtil.get().addBundle(
            BUNDLE, PasswordScripts.class.getClassLoader(), PasswordScripts.class.getName().replace('.', '/'));
        manager.addScriptModule("system.passwordtools", PasswordScripts.class, new PropertiesFileDocProvider());
    }

    @ScriptFunction(docBundlePrefix = BUNDLE)
    public static void openChangeWindow() {
        SwingUtilities.invokeLater(ChangePasswordDialog::open);
    }

    @ScriptFunction(docBundlePrefix = BUNDLE)
    public static void openAdminWindow() {
        SwingUtilities.invokeLater(() -> AdminDialog.open(null));
    }
}
