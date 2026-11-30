package io.github.bearinmindcat.passwordtools.client;

import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import javax.swing.SwingUtilities;

/**
 * Ctrl+/ (the / key or the number pad's) anywhere in the client opens the Password Tools window; Ctrl+Shift+P opens
 * it on My Password.
 */
final class Hotkey {
    private static final int CHECKED = InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK | InputEvent.ALT_DOWN_MASK
            | InputEvent.META_DOWN_MASK | InputEvent.ALT_GRAPH_DOWN_MASK;
    private static final int CTRL = InputEvent.CTRL_DOWN_MASK;
    private static final int CTRL_SHIFT = InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK;

    private static final KeyEventDispatcher DISPATCHER = e -> {
        int code = e.getKeyCode();
        int mods = e.getModifiersEx() & CHECKED;
        PasswordToolsWindow.Tab tab;
        if ((code == KeyEvent.VK_SLASH || code == KeyEvent.VK_DIVIDE) && mods == CTRL) {
            tab = null;
        } else if (code == KeyEvent.VK_P && mods == CTRL_SHIFT) {
            tab = PasswordToolsWindow.Tab.MY_PASSWORD;
        } else {
            return false;
        }
        if (e.getID() == KeyEvent.KEY_PRESSED) {
            SwingUtilities.invokeLater(() -> PasswordToolsWindow.open(tab));
        }
        return true;
    };

    private Hotkey() {
    }

    static void install() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(DISPATCHER);
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(DISPATCHER);
    }

    static void uninstall() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(DISPATCHER);
    }
}
