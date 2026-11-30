package io.github.bearinmindcat.passwordtools.gateway;

import com.inductiveautomation.ignition.common.licensing.LicenseState;
import com.inductiveautomation.ignition.gateway.clientcomm.ClientReqSession;
import com.inductiveautomation.ignition.gateway.model.AbstractGatewayModuleHook;
import com.inductiveautomation.ignition.gateway.model.GatewayContext;

/** Gateway entry point: answers the Vision clients' password requests. */
public class GatewayHook extends AbstractGatewayModuleHook {
    private GatewayContext context;
    private final Throttle throttle = new Throttle();

    @Override
    public void setup(GatewayContext context) {
        this.context = context;
    }

    @Override
    public void startup(LicenseState activationState) {
    }

    @Override
    public void shutdown() {
    }

    @Override
    public Object getRPCHandler(ClientReqSession session, String projectName) {
        return new PasswordRpcImpl(context, session, projectName, throttle);
    }

    @Override
    public boolean isFreeModule() {
        return true;
    }
}
