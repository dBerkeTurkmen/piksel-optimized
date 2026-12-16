package com.pikselblok.pikselagent.pathfinding;

/** How the path planner sees one block: whether a body can be in it, stand on it, or must avoid it. */
public enum PathCell {
    /** No collision (air, grass, flowers, carpet, ladders): the body can be here. */
    OPEN,
    /** Water without a collision shape: the body can swim here, no support needed. */
    WATER,
    /** Collision shape up to one block high and wide enough to stand on (full blocks, slabs, stairs). */
    SUPPORT,
    /** Collides but cannot be stood on safely: fences, walls, doors, open trapdoors, panes seen edge-on. */
    BLOCKED,
    /** Hurts or traps the body: fire, magma, cactus, sweet berry bush, powder snow, cobweb, campfire. */
    DANGER,
    /** Lava: never entered, and cells next to it cost extra. */
    LAVA,
    /** Chunk not loaded or below the world: treated as a wall until it loads. */
    UNLOADED;

    public boolean isPassable() {
        return this == OPEN || this == WATER;
    }

    public boolean isSupport() {
        return this == SUPPORT;
    }

    public boolean isHazard() {
        return this == DANGER || this == LAVA;
    }
}
