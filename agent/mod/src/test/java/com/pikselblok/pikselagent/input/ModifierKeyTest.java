package com.pikselblok.pikselagent.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ModifierKeyTest {
    @Test
    void parsesRequestNames() {
        assertEquals(ModifierKey.CONTROL, ModifierKey.fromRequestName("Ctrl"));
        assertEquals(ModifierKey.SUPER, ModifierKey.fromRequestName("cmd"));
        assertThrows(IllegalArgumentException.class, () -> ModifierKey.fromRequestName("hyper"));
    }

    @Test
    void knowsWhichKeysAreModifiers() {
        assertEquals(ModifierKey.SHIFT, ModifierKey.ofVanillaKeyName("key.keyboard.right.shift"));
        assertEquals(ModifierKey.ALT, ModifierKey.ofVanillaKeyName("key.keyboard.left.alt"));
        assertNull(ModifierKey.ofVanillaKeyName("key.keyboard.g"));
    }
}
