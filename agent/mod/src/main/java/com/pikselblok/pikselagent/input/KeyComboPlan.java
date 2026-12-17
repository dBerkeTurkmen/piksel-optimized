package com.pikselblok.pikselagent.input;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Key events of a chord like F3+G or Ctrl+A: press in order, release in reverse. Each event carries the modifiers
 * held at that moment (a modifier key in the chord counts for the keys pressed after it), as a real keyboard reports.
 */
record KeyComboPlan(List<KeyStroke> presses, List<KeyStroke> releases) {
    record KeyStroke(String vanillaKeyName, boolean press, Set<ModifierKey> modifiers) {}

    static KeyComboPlan of(List<String> vanillaKeyNames, Set<ModifierKey> requestModifiers) {
        if (vanillaKeyNames.isEmpty()) {
            throw new IllegalArgumentException("keys must not be empty");
        }
        if (new HashSet<>(vanillaKeyNames).size() != vanillaKeyNames.size()) {
            throw new IllegalArgumentException("a key appears twice in " + vanillaKeyNames);
        }
        EnumSet<ModifierKey> held = requestModifiers.isEmpty()
                ? EnumSet.noneOf(ModifierKey.class)
                : EnumSet.copyOf(requestModifiers);
        List<KeyStroke> presses = new ArrayList<>();
        for (String keyName : vanillaKeyNames) {
            presses.add(new KeyStroke(keyName, true, EnumSet.copyOf(held)));
            ModifierKey modifier = ModifierKey.ofVanillaKeyName(keyName);
            if (modifier != null) {
                held.add(modifier);
            }
        }
        List<KeyStroke> releases = new ArrayList<>();
        for (int index = vanillaKeyNames.size() - 1; index >= 0; index--) {
            String keyName = vanillaKeyNames.get(index);
            ModifierKey modifier = ModifierKey.ofVanillaKeyName(keyName);
            if (modifier != null && !requestModifiers.contains(modifier)) {
                held.remove(modifier);
            }
            releases.add(new KeyStroke(keyName, false, EnumSet.copyOf(held)));
        }
        return new KeyComboPlan(List.copyOf(presses), List.copyOf(releases));
    }
}
