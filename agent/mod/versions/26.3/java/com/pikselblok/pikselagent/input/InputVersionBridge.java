package com.pikselblok.pikselagent.input;

import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.sdl.SDLKeyboard;

/** 26.3 copy of the 26.4 class: SDL codes, but the key event has no repeat flag yet. */
final class InputVersionBridge {
    static final String KEY_CODE_SYSTEM = "SDL scancode";

    private InputVersionBridge() {}

    static KeyEvent keyEvent(int key, int modifiers) {
        int keycode = SDLKeyboard.SDL_GetKeyFromScancode(key, (short) modifiers, true);
        return new KeyEvent(key, keycode, modifiers);
    }

    static CharacterEvent characterEvent(int codepoint) {
        return new CharacterEvent(codepoint);
    }
}
