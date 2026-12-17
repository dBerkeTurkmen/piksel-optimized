package com.pikselblok.pikselagent.input;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** A modifier carried in an input event's modifier bits. The bit values per release live in InputDispatch. */
enum ModifierKey {
    SHIFT,
    CONTROL,
    ALT,
    SUPER;

    /** Parses a request's modifier name: "shift", "ctrl"/"control", "alt", "super"/"win"/"cmd". */
    static ModifierKey fromRequestName(String name) {
        return switch (name.trim().toLowerCase(Locale.ROOT)) {
            case "shift" -> SHIFT;
            case "ctrl", "control" -> CONTROL;
            case "alt" -> ALT;
            case "super", "win", "cmd", "meta" -> SUPER;
            default -> throw new IllegalArgumentException("unknown modifier " + name + "; use shift, ctrl, alt or super");
        };
    }

    /** The modifier a key itself is (for "key.keyboard.left.shift" SHIFT), or null for an ordinary key. */
    static @Nullable ModifierKey ofVanillaKeyName(String vanillaKeyName) {
        return switch (vanillaKeyName) {
            case "key.keyboard.left.shift", "key.keyboard.right.shift" -> SHIFT;
            case "key.keyboard.left.control", "key.keyboard.right.control" -> CONTROL;
            case "key.keyboard.left.alt", "key.keyboard.right.alt" -> ALT;
            case "key.keyboard.left.win", "key.keyboard.right.win" -> SUPER;
            default -> null;
        };
    }
}
