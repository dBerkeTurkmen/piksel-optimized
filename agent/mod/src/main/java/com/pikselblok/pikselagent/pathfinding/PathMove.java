package com.pikselblok.pikselagent.pathfinding;

import java.util.Locale;

/** How the body reaches a path node; the executor drives each kind differently. */
public enum PathMove {
    WALK,
    /** Jump onto a block one higher. */
    STEP_UP,
    /** Walk off an edge and fall up to 3 blocks onto ground, or further into water. */
    DROP,
    /** Feet in water: horizontal swim, or rising/sinking one block. */
    SWIM;

    public String jsonName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
