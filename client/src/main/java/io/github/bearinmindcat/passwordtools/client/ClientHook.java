package io.github.bearinmindcat.passwordtools.client;

import com.inductiveautomation.ignition.client.model.ClientContext;
import com.inductiveautomation.ignition.common.licensing.LicenseState;
import com.inductiveautomation.ignition.common.script.ScriptManager;
import com.inductiveautomation.vision.api.client.AbstractClientModuleHook;

/**
 * Vision client entry point. Vision starts client hooks after each sign-in and stops them at sign-out, so the expiry
 * check here runs once per sign-in.
 */
public class ClientHook extends AbstractClientModuleHook {
    private static volatile ClientContext context;

    static ClientContext context() {
        return context;
    }

    @Override
    public void startup(ClientContext clientContext, LicenseState activationState) throws Exception {
        context = clientContext;
        Hotkey.install();
        ExpiryCheck.start();
    }

    @Override
    public void initializeScriptManager(ScriptManager manager) {
        PasswordScripts.register(manager);
    }

    @Override
    public void shutdown() {
        ExpiryCheck.stop();
        Hotkey.uninstall();
        Ui.closeAll();
    }
}
