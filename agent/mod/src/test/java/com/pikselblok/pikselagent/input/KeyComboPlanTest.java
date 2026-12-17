package com.pikselblok.pikselagent.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class KeyComboPlanTest {
    private static final String F3 = "key.keyboard.f3";
    private static final String G = "key.keyboard.g";
    private static final String CONTROL = "key.keyboard.left.control";
    private static final String A = "key.keyboard.a";

    @Test
    void pressesInOrderAndReleasesInReverse() {
        KeyComboPlan plan = KeyComboPlan.of(List.of(F3, G), Set.of());
        assertEquals(List.of(F3, G), plan.presses().stream().map(KeyComboPlan.KeyStroke::vanillaKeyName).toList());
        assertEquals(List.of(G, F3), plan.releases().stream().map(KeyComboPlan.KeyStroke::vanillaKeyName).toList());
        assertEquals(true, plan.presses().get(0).press());
        assertEquals(false, plan.releases().get(0).press());
        assertEquals(Set.of(), plan.presses().get(1).modifiers());
    }

    @Test
    void heldModifierKeyCountsForLaterKeysUntilReleased() {
        KeyComboPlan plan = KeyComboPlan.of(List.of(CONTROL, A), Set.of());
        assertEquals(Set.of(), plan.presses().get(0).modifiers());
        assertEquals(Set.of(ModifierKey.CONTROL), plan.presses().get(1).modifiers());
        assertEquals(Set.of(ModifierKey.CONTROL), plan.releases().get(0).modifiers());
        assertEquals(Set.of(), plan.releases().get(1).modifiers());
    }

    @Test
    void requestModifiersApplyToEveryEvent() {
        KeyComboPlan plan = KeyComboPlan.of(List.of(A), Set.of(ModifierKey.SHIFT));
        assertEquals(Set.of(ModifierKey.SHIFT), plan.presses().get(0).modifiers());
        assertEquals(Set.of(ModifierKey.SHIFT), plan.releases().get(0).modifiers());
    }

    @Test
    void rejectsEmptyAndRepeatedKeys() {
        assertThrows(IllegalArgumentException.class, () -> KeyComboPlan.of(List.of(), Set.of()));
        assertThrows(IllegalArgumentException.class, () -> KeyComboPlan.of(List.of(G, G), Set.of()));
    }
}
