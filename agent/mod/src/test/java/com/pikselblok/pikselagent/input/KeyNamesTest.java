package com.pikselblok.pikselagent.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class KeyNamesTest {
    @Test
    void plainNamesGetTheVanillaPrefix() {
        assertEquals("key.keyboard.f3", KeyNames.vanillaKeyName("f3"));
        assertEquals("key.keyboard.g", KeyNames.vanillaKeyName("G"));
        assertEquals("key.keyboard.escape", KeyNames.vanillaKeyName(" Escape "));
    }

    @Test
    void underscoresAndSpacesBecomeDots() {
        assertEquals("key.keyboard.left.shift", KeyNames.vanillaKeyName("left_shift"));
        assertEquals("key.keyboard.page.down", KeyNames.vanillaKeyName("Page Down"));
        assertEquals("key.keyboard.page.down", KeyNames.vanillaKeyName("page_down"));
    }

    @Test
    void aliasesMapToVanillaNames() {
        assertEquals("key.keyboard.escape", KeyNames.vanillaKeyName("esc"));
        assertEquals("key.keyboard.enter", KeyNames.vanillaKeyName("return"));
        assertEquals("key.keyboard.left.control", KeyNames.vanillaKeyName("ctrl"));
        assertEquals("key.keyboard.left.shift", KeyNames.vanillaKeyName("shift"));
        assertEquals("key.keyboard.grave.accent", KeyNames.vanillaKeyName("backtick"));
    }

    @Test
    void vanillaNamesPassThrough() {
        assertEquals("key.keyboard.left.bracket", KeyNames.vanillaKeyName("key.keyboard.left.bracket"));
    }

    @Test
    void singleDigitIsTheDigitKeyAndLongerNumbersAreGlfwCodes() {
        assertEquals("key.keyboard.1", KeyNames.vanillaKeyName("1"));
        assertEquals("key.keyboard.escape", KeyNames.vanillaKeyName("256"));
        assertEquals("key.keyboard.f3", KeyNames.vanillaKeyName("292"));
        assertEquals("key.keyboard.a", KeyNames.vanillaKeyName("65"));
        assertEquals("key.keyboard.left.shift", KeyNames.vanillaKeyName("340"));
    }

    @Test
    void rejectsUnknownGlfwCodeAndEmptyName() {
        assertThrows(IllegalArgumentException.class, () -> KeyNames.vanillaKeyName("999"));
        assertThrows(IllegalArgumentException.class, () -> KeyNames.vanillaKeyName("  "));
    }
}
