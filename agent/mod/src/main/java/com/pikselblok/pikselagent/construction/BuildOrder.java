package com.pikselblok.pikselagent.construction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Orders placements so each block has something to be placed against: layer by layer from the bottom, and inside a
 * layer outward from cells that already touch something solid (the world or an earlier cell). Blocks that hang on
 * another block (torches, buttons, doors, carpets, ...) come after all structural blocks. The builder still checks
 * support at run time and skips ahead when a cell is not ready, so this is the preferred order, not a hard schedule.
 */
final class BuildOrder {
    enum Kind {
        /** Needs any clickable neighbour. */
        STRUCTURAL,
        /** Falls unless the cell below is solid (sand, gravel, concrete powder, anvils). */
        GRAVITY,
        /** Needs a specific neighbour that is usually part of the build; placed last. */
        ATTACHED
    }

    record Cell(int x, int y, int z, Kind kind) {}

    /** Answers whether the world already has a solid block at a position (before anything is built). */
    @FunctionalInterface
    interface SolidWorld {
        boolean isSolid(int x, int y, int z);
    }

    private static final int[][] NEIGHBOUR_OFFSETS = {{0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}};
    private static final int[][] HORIZONTAL_OFFSETS = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};

    private BuildOrder() {}

    /** Indices into {@code cells} in build order. */
    static List<Integer> order(List<Cell> cells, SolidWorld world) {
        Map<Long, Integer> indexByPosition = new HashMap<>();
        for (int index = 0; index < cells.size(); index++) {
            Cell cell = cells.get(index);
            indexByPosition.put(key(cell.x(), cell.y(), cell.z()), index);
        }
        Map<Integer, List<Integer>> structuralByLayer = new HashMap<>();
        List<Integer> attached = new ArrayList<>();
        for (int index = 0; index < cells.size(); index++) {
            if (cells.get(index).kind() == Kind.ATTACHED) {
                attached.add(index);
            } else {
                structuralByLayer.computeIfAbsent(cells.get(index).y(), layer -> new ArrayList<>()).add(index);
            }
        }
        List<Integer> ordered = new ArrayList<>(cells.size());
        Set<Integer> placed = new HashSet<>();
        structuralByLayer.keySet().stream().sorted().forEach(layer -> orderLayer(
                cells, structuralByLayer.get(layer), indexByPosition, placed, world, ordered));
        attached.sort(Comparator.comparingInt((Integer index) -> cells.get(index).y())
                .thenComparingInt(index -> cells.get(index).x())
                .thenComparingInt(index -> cells.get(index).z()));
        ordered.addAll(attached);
        return ordered;
    }

    private static void orderLayer(List<Cell> cells, List<Integer> layer, Map<Long, Integer> indexByPosition,
            Set<Integer> placed, SolidWorld world, List<Integer> ordered) {
        layer.sort(Comparator.comparingInt((Integer index) -> cells.get(index).x())
                .thenComparingInt(index -> cells.get(index).z()));
        Set<Integer> inLayer = new HashSet<>(layer);
        Set<Integer> queued = new HashSet<>();
        ArrayDeque<Integer> frontier = new ArrayDeque<>();
        for (int index : layer) {
            if (isSupported(cells.get(index), indexByPosition, placed, world)) {
                frontier.add(index);
                queued.add(index);
            }
        }
        // Cells floating at the start of their layer seed a second pass, so they still come out bottom-up.
        List<Integer> unsupported = new ArrayList<>();
        for (int index : layer) {
            if (!queued.contains(index)) {
                unsupported.add(index);
            }
        }
        spread(cells, frontier, queued, inLayer, indexByPosition, placed, ordered);
        for (int index : unsupported) {
            if (!queued.contains(index)) {
                frontier.add(index);
                queued.add(index);
                spread(cells, frontier, queued, inLayer, indexByPosition, placed, ordered);
            }
        }
    }

    private static void spread(List<Cell> cells, ArrayDeque<Integer> frontier, Set<Integer> queued, Set<Integer> inLayer,
            Map<Long, Integer> indexByPosition, Set<Integer> placed, List<Integer> ordered) {
        while (!frontier.isEmpty()) {
            int index = frontier.poll();
            ordered.add(index);
            placed.add(index);
            Cell cell = cells.get(index);
            for (int[] offset : HORIZONTAL_OFFSETS) {
                Integer neighbour = indexByPosition.get(key(cell.x() + offset[0], cell.y(), cell.z() + offset[2]));
                if (neighbour != null && inLayer.contains(neighbour) && queued.add(neighbour)) {
                    frontier.add(neighbour);
                }
            }
        }
    }

    private static boolean isSupported(Cell cell, Map<Long, Integer> indexByPosition, Set<Integer> placed,
            SolidWorld world) {
        if (cell.kind() == Kind.GRAVITY) {
            return isSolidOrPlaced(cell.x(), cell.y() - 1, cell.z(), indexByPosition, placed, world);
        }
        for (int[] offset : NEIGHBOUR_OFFSETS) {
            if (isSolidOrPlaced(cell.x() + offset[0], cell.y() + offset[1], cell.z() + offset[2], indexByPosition,
                    placed, world)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSolidOrPlaced(int x, int y, int z, Map<Long, Integer> indexByPosition, Set<Integer> placed,
            SolidWorld world) {
        Integer index = indexByPosition.get(key(x, y, z));
        return (index != null && placed.contains(index)) || world.isSolid(x, y, z);
    }

    static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }
}
