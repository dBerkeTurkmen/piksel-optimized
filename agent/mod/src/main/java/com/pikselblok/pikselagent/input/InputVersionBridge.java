package com.pikselblok.pikselagent.input;

import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.sdl.SDLKeyboard;

/**
 * Input event records whose shape differs per release. This is the 26.4 copy; versions/26.3, versions/26.2 (also
 * used by 26.1.2) and mod-1.21.11 have their own with the same signatures.
 */
final class InputVersionBridge {
    /** What InputConstants key values are in this release, reported to the caller. */
    static final String KEY_CODE_SYSTEM = "SDL scancode";

    private InputVersionBridge() {}

    // 26.4 events carry the SDL keycode next to the scancode; shortcuts such as Ctrl+C read the keycode.
    static KeyEvent keyEvent(int key, int modifiers) {
        int keycode = SDLKeyboard.SDL_GetKeyFromScancode(key, (short) modifiers, true);
        return new KeyEvent(key, keycode, modifiers, false);
    }

    static CharacterEvent characterEvent(int codepoint) {
        return new CharacterEvent(codepoint);
    }
}
