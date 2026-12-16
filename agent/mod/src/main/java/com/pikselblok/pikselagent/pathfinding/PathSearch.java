package com.pikselblok.pikselagent.pathfinding;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import org.jspecify.annotations.Nullable;

/**
 * A* that can run in slices: the caller gives it a few milliseconds per client tick so a long search never freezes a
 * frame, and world reads stay on the client thread. Not thread-safe; one thread drives it.
 */
final class PathSearch {
    /** Slightly greedy: far targets finish in far fewer expansions, paths stay within a few percent of optimal. */
    private static final double HEURISTIC_WEIGHT = 1.25;
    private static final int EXPANSIONS_BETWEEN_CLOCK_CHECKS = 64;

    private static final class SearchNode {
        final int x;
        final int y;
        final int z;
        double costFromStart;
        @Nullable SearchNode parent;
        PathMove move = PathMove.WALK;
        boolean closed;

        SearchNode(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private record QueueEntry(SearchNode node, double priority) {}

    private final PathMoveRules rules;
    private final PathGoal goal;
    private final int maxNodes;
    private final long timeBudgetNanos;
    private final SearchNode startNode;
    private final Map<Long, SearchNode> nodesByKey = new HashMap<>();
    private final PriorityQueue<QueueEntry> openQueue =
            new PriorityQueue<>((first, second) -> Double.compare(first.priority(), second.priority()));
    private SearchNode closestNode;
    private double closestDistance;
    private int expandedNodes;
    private long spentNanos;
    private long currentSliceStartNanos;
    private @Nullable PathPlan result;

    PathSearch(PathWorld world, int startX, int startY, int startZ, PathGoal goal, int maxNodes, long timeBudgetMillis) {
        if (maxNodes < 1) {
            throw new IllegalArgumentException("maxNodes must be at least 1");
        }
        if (timeBudgetMillis < 1) {
            throw new IllegalArgumentException("timeBudgetMs must be at least 1");
        }
        this.rules = new PathMoveRules(world);
        this.goal = goal;
        this.maxNodes = maxNodes;
        this.timeBudgetNanos = timeBudgetMillis * 1_000_000L;
        this.startNode = new SearchNode(startX, startY, startZ);
        nodesByKey.put(PathNode.packKey(startX, startY, startZ), startNode);
        openQueue.add(new QueueEntry(startNode, priorityOf(startNode)));
        this.closestNode = startNode;
        this.closestDistance = goal.distanceFrom(startX, startY, startZ);
    }

    boolean isFinished() {
        return result != null;
    }

    PathPlan result() {
        PathPlan finished = result;
        if (finished == null) {
            throw new IllegalStateException("search still running");
        }
        return finished;
    }

    PathPlan runToCompletion() {
        while (!advance(timeBudgetNanos)) {
            // Each call spends budget, so this ends once the time budget is used up.
        }
        return result();
    }

    /** Searches for at most {@code sliceNanos}; returns true once a result is ready. */
    boolean advance(long sliceNanos) {
        if (result != null) {
            return true;
        }
        long sliceStart = System.nanoTime();
        currentSliceStartNanos = sliceStart;
        long sliceEnd = sliceStart + Math.min(sliceNanos, timeBudgetNanos - spentNanos);
        int expansionsSinceClockCheck = 0;
        try {
            while (true) {
                if (openQueue.isEmpty()) {
                    finish(closestNode, "exhausted");
                    return true;
                }
                if (expandedNodes >= maxNodes) {
                    finish(closestNode, "node_limit");
                    return true;
                }
                if (++expansionsSinceClockCheck >= EXPANSIONS_BETWEEN_CLOCK_CHECKS) {
                    expansionsSinceClockCheck = 0;
                    if (System.nanoTime() >= sliceEnd) {
                        break;
                    }
                }
                SearchNode current = openQueue.poll().node();
                if (current.closed) {
                    continue;
                }
                current.closed = true;
                expandedNodes++;
                if (goal.isReachedAt(current.x, current.y, current.z)) {
                    finish(current, "reached");
                    return true;
                }
                rememberIfClosest(current);
                rules.forEachNeighbour(current.x, current.y, current.z,
                        (x, y, z, move, cost) -> relax(current, x, y, z, move, cost));
            }
        } finally {
            spentNanos += System.nanoTime() - sliceStart;
        }
        if (spentNanos >= timeBudgetNanos) {
            currentSliceStartNanos = System.nanoTime();
            finish(closestNode, "time_budget");
            return true;
        }
        return false;
    }

    private void relax(SearchNode from, int x, int y, int z, PathMove move, double cost) {
        double costFromStart = from.costFromStart + cost;
        long key = PathNode.packKey(x, y, z);
        SearchNode node = nodesByKey.get(key);
        if (node == null) {
            node = new SearchNode(x, y, z);
            nodesByKey.put(key, node);
        } else if (costFromStart >= node.costFromStart) {
            return;
        }
        node.costFromStart = costFromStart;
        node.parent = from;
        node.move = move;
        // The weighted estimate is not consistent, so a cheaper way into a closed node reopens it.
        node.closed = false;
        openQueue.add(new QueueEntry(node, priorityOf(node)));
    }

    private double priorityOf(SearchNode node) {
        return node.costFromStart + HEURISTIC_WEIGHT * goal.estimateCost(node.x, node.y, node.z);
    }

    private void rememberIfClosest(SearchNode node) {
        double distance = goal.distanceFrom(node.x, node.y, node.z);
        if (distance < closestDistance - 1e-9
                || (Math.abs(distance - closestDistance) <= 1e-9 && node.costFromStart < closestNode.costFromStart)) {
            closestNode = node;
            closestDistance = distance;
        }
    }

    private void finish(SearchNode end, String outcome) {
        List<PathNode> nodes = new ArrayList<>();
        for (SearchNode node = end; node != startNode && node != null; node = node.parent) {
            nodes.add(new PathNode(node.x, node.y, node.z, node.move));
        }
        Collections.reverse(nodes);
        result = new PathPlan(startNode.x, startNode.y, startNode.z, nodes, goal.isReachedAt(end.x, end.y, end.z),
                end.costFromStart, goal.distanceFrom(end.x, end.y, end.z), expandedNodes,
                (spentNanos + System.nanoTime() - currentSliceStartNanos) / 1_000_000L,
                outcome);
    }
}
