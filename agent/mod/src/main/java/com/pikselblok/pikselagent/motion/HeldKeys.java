package com.pikselblok.pikselagent.motion;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.client.KeyMapping;

/**
 * Holds and releases key mappings for one movement job. Only keys this instance pressed are released, so a key the
 * user holds is left alone. Same toggle handling as pathfinding's MovementKeys (kept separate on purpose: that walker
 * is owned by another feature). Client thread only.
 */
public final class HeldKeys {
    private final Set<KeyMapping> keysPressedByJob = Collections.newSetFromMap(new IdentityHashMap<>());

    public void set(KeyMapping mapping, boolean wanted) {
        if (wanted) {
            if (!mapping.isDown()) {
                setDownToggleAware(mapping, true);
                keysPressedByJob.add(mapping);
            }
        } else if (keysPressedByJob.remove(mapping) && mapping.isDown()) {
            setDownToggleAware(mapping, false);
        }
    }

    public boolean isHeldByJob(KeyMapping mapping) {
        return keysPressedByJob.contains(mapping) && mapping.isDown();
    }

    public void releaseAll() {
        for (KeyMapping mapping : keysPressedByJob.toArray(KeyMapping[]::new)) {
            set(mapping, false);
        }
    }

    /** A real click, as the attack key gives: the game acts on it in its next tick (attack, swing, cooldown reset). */
    public static void click(KeyMapping mapping) {
        KeyMapping.click(InputConstants.getKey(mapping.saveString()));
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
