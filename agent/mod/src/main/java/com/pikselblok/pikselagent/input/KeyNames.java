package com.pikselblok.pikselagent.input;

import java.util.Locale;

/**
 * Turns the key names an agent writes ("f3", "left_shift", "Page Down", "esc", 292) into vanilla key names
 * ("key.keyboard.f3"), which InputConstants.getKey resolves to the running release's key code. Pure, no game types.
 */
final class KeyNames {
    static final String KEYBOARD_PREFIX = "key.keyboard.";

    private KeyNames() {}

    static String vanillaKeyName(String requestedKey) {
        String trimmed = requestedKey.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("empty key name");
        }
        // Single digits stay digit keys ("1" is the 1 key, not GLFW code 1); multi-digit numbers are GLFW codes.
        if (trimmed.chars().allMatch(Character::isDigit) && trimmed.length() > 1) {
            return KEYBOARD_PREFIX + nameOfGlfwCode(Integer.parseInt(trimmed));
        }
        String name = trimmed.startsWith(KEYBOARD_PREFIX) ? trimmed.substring(KEYBOARD_PREFIX.length()) : trimmed;
        name = name.replace('_', '.').replace(' ', '.');
        return KEYBOARD_PREFIX + alias(name);
    }

    private static String nameOfGlfwCode(int glfwKeyCode) {
        String name = GlfwKeyCodes.vanillaNameOf(glfwKeyCode);
        if (name == null) {
            throw new IllegalArgumentException("no key has GLFW code " + glfwKeyCode);
        }
        return name;
    }

    private static String alias(String name) {
        return switch (name) {
            case "esc" -> "escape";
            case "return" -> "enter";
            case "shift", "lshift" -> "left.shift";
            case "rshift" -> "right.shift";
            case "ctrl", "control", "lctrl", "left.ctrl" -> "left.control";
            case "rctrl", "right.ctrl" -> "right.control";
            case "alt", "lalt" -> "left.alt";
            case "ralt", "altgr" -> "right.alt";
            case "win", "super", "meta", "cmd", "command" -> "left.win";
            case "pgup", "pageup" -> "page.up";
            case "pgdn", "pagedown" -> "page.down";
            case "del" -> "delete";
            case "ins" -> "insert";
            case "bksp" -> "backspace";
            case "capslock", "caps" -> "caps.lock";
            case "numlock" -> "num.lock";
            case "scrolllock" -> "scroll.lock";
            case "printscreen", "prtsc" -> "print.screen";
            case "arrow.up", "uparrow" -> "up";
            case "arrow.down", "downarrow" -> "down";
            case "arrow.left", "leftarrow" -> "left";
            case "arrow.right", "rightarrow" -> "right";
            case "grave", "backtick", "tilde" -> "grave.accent";
            default -> name;
        };
    }
}
