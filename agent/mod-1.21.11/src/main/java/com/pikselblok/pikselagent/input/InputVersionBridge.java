package com.pikselblok.pikselagent.input;

import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

/** 1.21.11 copy of the 26.4 class: GLFW key codes, and the character event still carries modifier bits. */
final class InputVersionBridge {
    static final String KEY_CODE_SYSTEM = "GLFW key code";

    private InputVersionBridge() {}

    static KeyEvent keyEvent(int key, int modifiers) {
        return new KeyEvent(key, GLFW.glfwGetKeyScancode(key), modifiers);
    }

    static CharacterEvent characterEvent(int codepoint) {
        return new CharacterEvent(codepoint, 0);
    }
}
