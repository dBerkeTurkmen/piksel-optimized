package com.pikselblok.pikselagent.construction;

import net.minecraft.client.KeyMapping;

/**
 * Holds the sneak key while placing so clicking a chest, door or crafting table places against it instead of using
 * it. Releases only a press it made. Client thread only.
 */
final class SneakKey {
    private boolean pressedByBuilder;

    void hold(KeyMapping sneak) {
        if (!sneak.isDown()) {
            setDownToggleAware(sneak, true);
            pressedByBuilder = true;
        }
    }

    void release(KeyMapping sneak) {
        if (pressedByBuilder && sneak.isDown()) {
            setDownToggleAware(sneak, false);
        }
        pressedByBuilder = false;
    }

    // With "toggle sneak" on, setDown(true) flips the state and setDown(false) does nothing; see MovementKeys.
    private static void setDownToggleAware(KeyMapping mapping, boolean wanted) {
        mapping.setDown(wanted);
        if (mapping.isDown() != wanted) {
            mapping.setDown(true);
        }
    }
}
