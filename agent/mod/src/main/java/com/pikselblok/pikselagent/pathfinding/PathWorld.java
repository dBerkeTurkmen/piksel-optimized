package com.pikselblok.pikselagent.pathfinding;

/** The block grid the planner searches; the game adapter reads the client level, tests use a fake grid. */
@FunctionalInterface
public interface PathWorld {
    PathCell cellAt(int x, int y, int z);
}
