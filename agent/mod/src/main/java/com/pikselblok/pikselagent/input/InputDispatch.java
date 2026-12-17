package com.pikselblok.pikselagent.input;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.pikselblok.pikselagent.input.mixin.KeyboardHandlerInputInvoker;
import com.pikselblok.pikselagent.input.mixin.MouseHandlerInputAccessor;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonInfo;
import org.jspecify.annotations.Nullable;

/**
 * Feeds input into the game's own mouse and keyboard handlers, the entry points the window callbacks use, so global
 * keys, F3 combos, double-click timing, focus and key mappings behave as for a person. Client thread only.
 */
final class InputDispatch {
    // Same values for GLFW and SDL action codes in every release.
    static final int ACTION_RELEASE = 0;
    static final int ACTION_PRESS = 1;

    private InputDispatch() {}

    static MouseHandlerInputAccessor mouse(Minecraft minecraft) {
        return (MouseHandlerInputAccessor) minecraft.mouseHandler;
    }

    static KeyboardHandlerInputInvoker keyboard(Minecraft minecraft) {
        return (KeyboardHandlerInputInvoker) minecraft.keyboardHandler;
    }

    static long windowHandle(Minecraft minecraft) {
        return minecraft.getWindow().handle();
    }

    static Screen requireScreen(Minecraft minecraft, String whatNeedsIt) {
        Screen screen = GameVersionBridge.currentScreen(minecraft);
        if (screen == null) {
            throw new IllegalStateException("no screen open: " + whatNeedsIt);
        }
        return screen;
    }

    /** Puts the game's one mouse position at a GUI point; render, hover and hit tests all read it from there. */
    static void placeCursor(Minecraft minecraft, double guiX, double guiY) {
        Window window = minecraft.getWindow();
        GuiPointMath.requireInsideGui(guiX, guiY, window.getGuiScaledWidth(), window.getGuiScaledHeight());
        MouseHandlerInputAccessor mouse = mouse(minecraft);
        mouse.pikselblok$setXpos(GuiPointMath.guiToWindow(guiX, window.getScreenWidth(), window.getGuiScaledWidth()));
        mouse.pikselblok$setYpos(GuiPointMath.guiToWindow(guiY, window.getScreenHeight(), window.getGuiScaledHeight()));
    }

    static double cursorGuiX(Minecraft minecraft) {
        return minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
    }

    static double cursorGuiY(Minecraft minecraft) {
        return minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
    }

    /** API buttons are 0 left, 1 right, 2 middle; the release's own codes differ (GLFW 0/1/2, SDL 1/3/2). */
    static MouseButtonInfo buttonInfo(int apiButton, Set<ModifierKey> modifiers) {
        int nativeButton = switch (apiButton) {
            case 0 -> InputConstants.MOUSE_BUTTON_LEFT;
            case 1 -> InputConstants.MOUSE_BUTTON_RIGHT;
            case 2 -> InputConstants.MOUSE_BUTTON_MIDDLE;
            default -> throw new IllegalArgumentException("button must be 0 (left), 1 (right) or 2 (middle)");
        };
        return new MouseButtonInfo(nativeButton, modifierBits(modifiers));
    }

    static int modifierBits(Set<ModifierKey> modifiers) {
        int bits = 0;
        for (ModifierKey modifier : modifiers) {
            bits |= switch (modifier) {
                case SHIFT -> InputConstants.MOD_SHIFT;
                case CONTROL -> InputConstants.MOD_CONTROL;
                case ALT -> InputConstants.MOD_ALT;
                case SUPER -> InputConstants.MOD_SUPER;
            };
        }
        return bits;
    }

    static Set<ModifierKey> modifiers(@Nullable List<String> names, boolean shift, boolean control, boolean alt) {
        EnumSet<ModifierKey> modifiers = EnumSet.noneOf(ModifierKey.class);
        if (names != null) {
            for (String name : names) {
                modifiers.add(ModifierKey.fromRequestName(name));
            }
        }
        if (shift) {
            modifiers.add(ModifierKey.SHIFT);
        }
        if (control) {
            modifiers.add(ModifierKey.CONTROL);
        }
        if (alt) {
            modifiers.add(ModifierKey.ALT);
        }
        return modifiers;
    }

    static InputConstants.Key keyboardKey(String vanillaKeyName) {
        try {
            return InputConstants.getKey(vanillaKeyName);
        } catch (IllegalArgumentException exception) {
            // Unknown names reach Integer.parseInt inside getKey, which throws NumberFormatException.
            throw new IllegalArgumentException("unknown key " + vanillaKeyName
                    + "; use names like escape, enter, f3, g, left_shift, page_down, up, or a GLFW key code", exception);
        }
    }

    static void sendKey(Minecraft minecraft, InputConstants.Key key, int action, Set<ModifierKey> modifiers) {
        keyboard(minecraft).pikselblok$keyPress(
                windowHandle(minecraft), action, InputVersionBridge.keyEvent(key.getValue(), modifierBits(modifiers)));
    }

    static void sendCharacter(Minecraft minecraft, int codepoint) {
        keyboard(minecraft).pikselblok$charTyped(windowHandle(minecraft), InputVersionBridge.characterEvent(codepoint));
    }
}
