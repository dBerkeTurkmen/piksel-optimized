package com.pikselblok.pikselagent.pathfinding;

import java.util.List;

/**
 * Result of one search. A partial plan ends at the reached node closest to the goal; it is empty when the start is
 * already the closest (or already at the goal, then {@code reachesGoal} is true).
 *
 * @param nodes steps after the start, start excluded
 * @param outcome why the search ended: reached, node_limit, time_budget or exhausted
 */
public record PathPlan(
        int startX,
        int startY,
        int startZ,
        List<PathNode> nodes,
        boolean reachesGoal,
        double cost,
        double endDistanceToGoal,
        int expandedNodes,
        long searchMillis,
        String outcome) {
    public PathPlan {
        nodes = List.copyOf(nodes);
    }

    /** Blocks travelled along the path, horizontal and vertical. */
    public double lengthBlocks() {
        double length = 0;
        int previousX = startX;
        int previousY = startY;
        int previousZ = startZ;
        for (PathNode node : nodes) {
            double deltaX = node.x() - previousX;
            double deltaZ = node.z() - previousZ;
            length += Math.sqrt(deltaX * deltaX + deltaZ * deltaZ) + Math.abs(node.y() - previousY);
            previousX = node.x();
            previousY = node.y();
            previousZ = node.z();
        }
        return length;
    }
}
