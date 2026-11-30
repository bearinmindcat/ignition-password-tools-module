package io.github.bearinmindcat.passwordtools.client;

import com.inductiveautomation.ignition.client.gateway_interface.ModuleRPCFactory;
import io.github.bearinmindcat.passwordtools.common.Keys;
import io.github.bearinmindcat.passwordtools.common.PasswordRpc;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.SwingWorker;

/** Calls to the Gateway, off the Swing thread, with the answer delivered back on it. */
final class Rpc {

    private Rpc() {
    }

    static PasswordRpc gateway() {
        return ModuleRPCFactory.create(Keys.MODULE_ID, PasswordRpc.class);
    }

    /** Runs {@code call} in the background, then {@code done} on the Swing thread; failures become a not-OK map. */
    static void call(Function<PasswordRpc, Map<String, Object>> call, Consumer<Map<String, Object>> done) {
        new SwingWorker<Map<String, Object>, Void>() {
            @Override
            protected Map<String, Object> doInBackground() {
                return callNow(call);
            }

            @Override
            protected void done() {
                Map<String, Object> result;
                try {
                    result = get();
                } catch (Exception e) {
                    result = failure(e);
                }
                done.accept(result);
            }
        }.execute();
    }

    static Map<String, Object> callNow(Function<PasswordRpc, Map<String, Object>> call) {
        try {
            Map<String, Object> result = call.apply(gateway());
            return result == null ? failure(new IllegalStateException("no answer")) : result;
        } catch (Throwable t) {
            return failure(t);
        }
    }

    private static Map<String, Object> failure(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        Map<String, Object> out = new HashMap<>();
        out.put(Keys.OK, false);
        String text = root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
        if (text.contains("No RPC handler") || text.contains("no RPC handler")) {
            text = "The Password Tools module isn't running on the Gateway (" + text + ").";
        }
        out.put(Keys.MESSAGE, "Couldn't reach the Gateway: " + text);
        return out;
    }

    static boolean ok(Map<String, Object> result) {
        return Boolean.TRUE.equals(result.get(Keys.OK));
    }

    static String text(Map<String, Object> result, String key) {
        Object value = result.get(key);
        return value == null ? null : value.toString();
    }

    static Integer integer(Map<String, Object> result, String key) {
        Object value = result.get(key);
        return value instanceof Number ? ((Number) value).intValue() : null;
    }

    static long number(Map<String, Object> result, String key) {
        Object value = result.get(key);
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    static boolean flag(Map<String, Object> result, String key) {
        return Boolean.TRUE.equals(result.get(key));
    }
}
