package com.pikselblok.pikselagent.motion;

import java.util.HashSet;
import java.util.Set;

/** Open air above solid ground (y <= 0) inside a loaded square; solid blocks can be added. */
final class FakeFlightSpace implements FlightSpace {
    private final int loadedRadius;
    private final Set<Long> solid = new HashSet<>();

    FakeFlightSpace(int loadedRadius) {
        this.loadedRadius = loadedRadius;
    }

    @Override
    public boolean isOpen(int x, int y, int z) {
        if (Math.abs(x) > loadedRadius || Math.abs(z) > loadedRadius || y > 60) {
            return false;
        }
        return y > 0 && !solid.contains(key(x, y, z));
    }

    /** Fills a box with solid blocks, bounds inclusive. */
    FakeFlightSpace fill(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        for (int x = fromX; x <= toX; x++) {
            for (int y = fromY; y <= toY; y++) {
                for (int z = fromZ; z <= toZ; z++) {
                    solid.add(key(x, y, z));
                }
            }
        }
        return this;
    }

    FakeFlightSpace clear(int x, int y, int z) {
        solid.remove(key(x, y, z));
        return this;
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }
}
