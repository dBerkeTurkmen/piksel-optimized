package com.pikselblok.pikselagent.pathfinding;

import java.util.HashMap;
import java.util.Map;

/** Flat ground (support at y <= 0, feet at y = 1) inside a loaded square; overrides set single cells. */
final class FakePathWorld implements PathWorld {
    private final int loadedRadius;
    private final Map<Long, PathCell> overrides = new HashMap<>();

    FakePathWorld(int loadedRadius) {
        this.loadedRadius = loadedRadius;
    }

    @Override
    public PathCell cellAt(int x, int y, int z) {
        if (Math.abs(x) > loadedRadius || Math.abs(z) > loadedRadius) {
            return PathCell.UNLOADED;
        }
        PathCell override = overrides.get(PathNode.packKey(x, y, z));
        if (override != null) {
            return override;
        }
        return y <= 0 ? PathCell.SUPPORT : PathCell.OPEN;
    }

    FakePathWorld set(int x, int y, int z, PathCell cell) {
        overrides.put(PathNode.packKey(x, y, z), cell);
        return this;
    }

    /** Fills a box, bounds inclusive. */
    FakePathWorld fill(int fromX, int fromY, int fromZ, int toX, int toY, int toZ, PathCell cell) {
        for (int x = fromX; x <= toX; x++) {
            for (int y = fromY; y <= toY; y++) {
                for (int z = fromZ; z <= toZ; z++) {
                    set(x, y, z, cell);
                }
            }
        }
        return this;
    }
}
