package io.github.bearinmindcat.passwordtools.client;

import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import javax.swing.SwingUtilities;

/** Ctrl+Shift+P anywhere in the client opens the Change Password window. */
final class Hotkey {
    static final int KEY = KeyEvent.VK_P;
    static final int MODIFIERS = InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK;
    private static final int CHECKED = MODIFIERS | InputEvent.ALT_DOWN_MASK | InputEvent.META_DOWN_MASK | InputEvent.ALT_GRAPH_DOWN_MASK;

    private static final KeyEventDispatcher DISPATCHER = e -> {
        if (e.getKeyCode() == KEY && (e.getModifiersEx() & CHECKED) == MODIFIERS) {
            if (e.getID() == KeyEvent.KEY_PRESSED) {
                SwingUtilities.invokeLater(ChangePasswordDialog::open);
            }
            return true;
        }
        return false;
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
