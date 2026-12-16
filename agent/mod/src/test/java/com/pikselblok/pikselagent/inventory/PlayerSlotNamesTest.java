package com.pikselblok.pikselagent.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PlayerSlotNamesTest {
    @Test
    void namesHotbarMainArmorAndOffhand() {
        assertEquals("hotbar.0", PlayerSlotNames.ofInventoryIndex(0));
        assertEquals("hotbar.8", PlayerSlotNames.ofInventoryIndex(8));
        assertEquals("main.0", PlayerSlotNames.ofInventoryIndex(9));
        assertEquals("main.26", PlayerSlotNames.ofInventoryIndex(35));
        assertEquals("armor.feet", PlayerSlotNames.ofInventoryIndex(36));
        assertEquals("armor.head", PlayerSlotNames.ofInventoryIndex(39));
        assertEquals("offhand", PlayerSlotNames.ofInventoryIndex(40));
        assertEquals("extra.41", PlayerSlotNames.ofInventoryIndex(41));
    }

    @Test
    void groupIsTheNamePrefix() {
        assertEquals("hotbar", PlayerSlotNames.groupOfInventoryIndex(3));
        assertEquals("main", PlayerSlotNames.groupOfInventoryIndex(20));
        assertEquals("armor", PlayerSlotNames.groupOfInventoryIndex(37));
        assertEquals("offhand", PlayerSlotNames.groupOfInventoryIndex(40));
    }

    @Test
    void rejectsNegativeIndex() {
        assertThrows(IllegalArgumentException.class, () -> PlayerSlotNames.ofInventoryIndex(-1));
    }
}
