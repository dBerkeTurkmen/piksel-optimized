package com.pikselblok.pikselagent.motion;

/** The block grid the flight planner searches; the game adapter reads the client level, tests use a fake grid. */
@FunctionalInterface
public interface FlightSpace {
    /** True when a flying body may occupy this block: no collision, no lava or fire, chunk loaded. */
    boolean isOpen(int x, int y, int z);
}
