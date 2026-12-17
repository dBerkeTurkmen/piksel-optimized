package com.pikselblok.pikselagent.motion;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import org.jspecify.annotations.Nullable;

/**
 * Bounded 3D A* for a flying body two blocks tall: 26 neighbours, and a diagonal only when every axis-aligned part of
 * it is free too, so the 0.6-wide body never clips a corner. Runs in slices like the walking planner so a long search
 * never freezes a frame. Pure: the world comes in through {@link FlightSpace}. One thread drives it.
 */
public final class FlightSearch {
    private static final double HEURISTIC_WEIGHT = 1.2;
    /** Creative flight switches off when the feet touch ground, so paths keep a block of air below where they can. */
    private static final double GROUND_HUGGING_PENALTY = 1.5;
    private static final int EXPANSIONS_BETWEEN_CLOCK_CHECKS = 64;
    private static final int[][] DIRECTIONS = allDirections();

    private static final class SearchNode {
        final int x;
        final int y;
        final int z;
        double costFromStart;
        @Nullable SearchNode parent;
        boolean closed;

        SearchNode(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private record QueueEntry(SearchNode node, double priority) {}

    private final FlightSpace space;
    private final int goalX;
    private final int goalY;
    private final int goalZ;
    private final double tolerance;
    private final int maxNodes;
    private final long timeBudgetNanos;
    private final Map<Long, SearchNode> nodesByKey = new HashMap<>();
    private final PriorityQueue<QueueEntry> openQueue =
            new PriorityQueue<>((first, second) -> Double.compare(first.priority(), second.priority()));
    private SearchNode closestNode;
    private double closestDistance;
    private int expandedNodes;
    private long spentNanos;
    private @Nullable FlightPlan result;

    public FlightSearch(FlightSpace space, int startX, int startY, int startZ, int goalX, int goalY, int goalZ,
            double tolerance, int maxNodes, long timeBudgetMillis) {
        if (maxNodes < 1 || timeBudgetMillis < 1) {
            throw new IllegalArgumentException("maxNodes and timeBudgetMillis must be at least 1");
        }
        this.space = space;
        this.goalX = goalX;
        this.goalY = goalY;
        this.goalZ = goalZ;
        this.tolerance = tolerance;
        this.maxNodes = maxNodes;
        this.timeBudgetNanos = timeBudgetMillis * 1_000_000L;
        SearchNode startNode = new SearchNode(startX, startY, startZ);
        nodesByKey.put(packKey(startX, startY, startZ), startNode);
        this.closestNode = startNode;
        this.closestDistance = distanceToGoal(startX, startY, startZ);
        openQueue.add(new QueueEntry(startNode, priorityOf(startNode)));
    }

    public FlightPlan runToCompletion() {
        while (!advance(Long.MAX_VALUE)) {
            // advance returns false only when the slice ran out, which an unbounded slice never does.
        }
        return result();
    }

    public FlightPlan result() {
        FlightPlan finished = result;
        if (finished == null) {
            throw new IllegalStateException("search still running");
        }
        return finished;
    }

    /** Searches for up to {@code sliceNanos}; returns true once finished (then {@link #result} is ready). */
    public boolean advance(long sliceNanos) {
        if (result != null) {
            return true;
        }
        long sliceStart = System.nanoTime();
        int sinceClockCheck = 0;
        while (true) {
            QueueEntry entry = openQueue.poll();
            if (entry == null) {
                return finish(closestNode, "exhausted");
            }
            SearchNode node = entry.node();
            if (node.closed) {
                continue;
            }
            node.closed = true;
            expandedNodes++;
            double distance = distanceToGoal(node.x, node.y, node.z);
            if (distance <= tolerance) {
                return finish(node, "reached");
            }
            if (distance < closestDistance) {
                closestDistance = distance;
                closestNode = node;
            }
            if (expandedNodes >= maxNodes) {
                return finish(closestNode, "node_limit");
            }
            expand(node);
            if (++sinceClockCheck >= EXPANSIONS_BETWEEN_CLOCK_CHECKS) {
                sinceClockCheck = 0;
                long elapsed = System.nanoTime() - sliceStart;
                if (spentNanos + elapsed >= timeBudgetNanos) {
                    spentNanos += elapsed;
                    return finish(closestNode, "time_budget");
                }
                if (elapsed >= sliceNanos) {
                    spentNanos += elapsed;
                    return false;
                }
            }
        }
    }

    private void expand(SearchNode node) {
        for (int[] direction : DIRECTIONS) {
            if (!canMove(node.x, node.y, node.z, direction[0], direction[1], direction[2])) {
                continue;
            }
            int x = node.x + direction[0];
            int y = node.y + direction[1];
            int z = node.z + direction[2];
            double cost = node.costFromStart
                    + Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1] + direction[2] * direction[2])
                    + (space.isOpen(x, y - 1, z) ? 0.0 : GROUND_HUGGING_PENALTY);
            long key = packKey(x, y, z);
            SearchNode neighbour = nodesByKey.get(key);
            if (neighbour == null) {
                neighbour = new SearchNode(x, y, z);
                nodesByKey.put(key, neighbour);
            } else if (neighbour.closed || cost >= neighbour.costFromStart) {
                continue;
            }
            neighbour.costFromStart = cost;
            neighbour.parent = node;
            openQueue.add(new QueueEntry(neighbour, priorityOf(neighbour)));
        }
    }

    /** Every axis-aligned part of a diagonal must be free as well, so the body never cuts a corner. */
    private boolean canMove(int x, int y, int z, int dx, int dy, int dz) {
        for (int mask = 1; mask <= 7; mask++) {
            int partX = (mask & 1) != 0 ? dx : 0;
            int partY = (mask & 2) != 0 ? dy : 0;
            int partZ = (mask & 4) != 0 ? dz : 0;
            if ((partX != 0 || partY != 0 || partZ != 0) && !bodyFits(x + partX, y + partY, z + partZ)) {
                return false;
            }
        }
        return true;
    }

    private boolean bodyFits(int x, int y, int z) {
        return space.isOpen(x, y, z) && space.isOpen(x, y + 1, z);
    }

    private double priorityOf(SearchNode node) {
        double remaining = Math.max(0.0, distanceToGoal(node.x, node.y, node.z) - tolerance);
        return node.costFromStart + remaining * HEURISTIC_WEIGHT;
    }

    private double distanceToGoal(int x, int y, int z) {
        double dx = x - goalX;
        double dy = y - goalY;
        double dz = z - goalZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private boolean finish(SearchNode end, String outcome) {
        List<FlightWaypoint> path = new ArrayList<>();
        for (SearchNode node = end; node.parent != null; node = node.parent) {
            path.add(new FlightWaypoint(node.x, node.y, node.z));
        }
        Collections.reverse(path);
        SearchNode first = end;
        while (first.parent != null) {
            first = first.parent;
        }
        double endDistance = distanceToGoal(end.x, end.y, end.z);
        result = new FlightPlan(collapseStraightRuns(new FlightWaypoint(first.x, first.y, first.z), path),
                endDistance <= tolerance, outcome, expandedNodes, endDistance);
        return true;
    }

    /** Keeps only the waypoints where the direction changes, plus the last one. */
    static List<FlightWaypoint> collapseStraightRuns(FlightWaypoint start, List<FlightWaypoint> path) {
        List<FlightWaypoint> kept = new ArrayList<>();
        FlightWaypoint previous = start;
        for (int index = 0; index < path.size(); index++) {
            FlightWaypoint current = path.get(index);
            if (index + 1 < path.size()) {
                FlightWaypoint next = path.get(index + 1);
                boolean sameDirection = current.x() - previous.x() == next.x() - current.x()
                        && current.y() - previous.y() == next.y() - current.y()
                        && current.z() - previous.z() == next.z() - current.z();
                if (sameDirection) {
                    previous = current;
                    continue;
                }
            }
            kept.add(current);
            previous = current;
        }
        return kept;
    }

    private static long packKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    private static int[][] allDirections() {
        List<int[]> directions = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dy != 0 || dz != 0) {
                        directions.add(new int[] {dx, dy, dz});
                    }
                }
            }
        }
        return directions.toArray(int[][]::new);
    }
}
