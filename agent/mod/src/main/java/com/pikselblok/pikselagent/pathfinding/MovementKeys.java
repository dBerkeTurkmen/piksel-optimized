package com.pikselblok.pikselagent.pathfinding;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;

/**
 * Holds and releases movement keys for the walker. Only keys this class pressed are released, so a key the user holds
 * is left alone. Client thread only.
 */
final class MovementKeys {
    private final Set<KeyMapping> keysPressedByWalker = Collections.newSetFromMap(new IdentityHashMap<>());

    void apply(Options options, boolean forward, boolean sprint, boolean jump, boolean sneak) {
        setKey(options.keyUp, forward);
        setKey(options.keySprint, sprint);
        setKey(options.keyJump, jump);
        setKey(options.keyShift, sneak);
    }

    void releaseAll() {
        for (KeyMapping mapping : keysPressedByWalker.toArray(KeyMapping[]::new)) {
            setKey(mapping, false);
        }
    }

    private void setKey(KeyMapping mapping, boolean wanted) {
        if (wanted) {
            if (!mapping.isDown()) {
                setDownToggleAware(mapping, true);
                keysPressedByWalker.add(mapping);
            }
        } else if (keysPressedByWalker.remove(mapping) && mapping.isDown()) {
            setDownToggleAware(mapping, false);
        }
    }

    /**
     * With "toggle sprint/sneak" on, ToggleKeyMapping.setDown(true) flips the state and setDown(false) does nothing, so
     * a press is the only way to release it. Calling this only on a state change keeps it from flipping every tick.
     */
    private static void setDownToggleAware(KeyMapping mapping, boolean wanted) {
        mapping.setDown(wanted);
        if (mapping.isDown() != wanted) {
            mapping.setDown(true);
        }
    }
}
