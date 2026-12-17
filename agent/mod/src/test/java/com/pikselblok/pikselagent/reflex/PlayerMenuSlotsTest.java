package com.pikselblok.pikselagent.reflex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PlayerMenuSlotsTest {
    @Test
    void hotbarIsShiftedToTheBottomOfTheMenuAndMainKeepsItsIndex() {
        assertEquals(36, PlayerMenuSlots.ofInventoryIndex(0));
        assertEquals(44, PlayerMenuSlots.ofInventoryIndex(8));
        assertEquals(9, PlayerMenuSlots.ofInventoryIndex(9));
        assertEquals(35, PlayerMenuSlots.ofInventoryIndex(35));
    }

    @Test
    void armorPiecesRunHeadToFeetFromSlotFive() {
        assertEquals(5, PlayerMenuSlots.ofArmorPiece(0));
        assertEquals(8, PlayerMenuSlots.ofArmorPiece(3));
    }

    @Test
    void rejectsIndicesOutsideTheStorage() {
        assertThrows(IllegalArgumentException.class, () -> PlayerMenuSlots.ofInventoryIndex(36));
        assertThrows(IllegalArgumentException.class, () -> PlayerMenuSlots.ofArmorPiece(4));
    }
}
