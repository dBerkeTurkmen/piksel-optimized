package com.pikselblok.pikselagent.pathfinding;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Turns a plan into the /path/plan answer: totals, turning points, and optionally every node. */
final class PathPlanJson {
    static final int MAX_WAYPOINTS = 100;
    static final int MAX_LISTED_NODES = 2000;

    private PathPlanJson() {}

    static JsonObject summarize(PathPlan plan, boolean includeNodes) {
        JsonObject summary = new JsonObject();
        summary.addProperty("reachesGoal", plan.reachesGoal());
        summary.addProperty("outcome", plan.outcome());
        summary.addProperty("nodeCount", plan.nodes().size());
        summary.addProperty("lengthBlocks", GotoJob.roundToHundredths(plan.lengthBlocks()));
        summary.addProperty("cost", GotoJob.roundToHundredths(plan.cost()));
        summary.addProperty("endDistanceToGoal", GotoJob.roundToHundredths(plan.endDistanceToGoal()));
        summary.addProperty("expandedNodes", plan.expandedNodes());
        summary.addProperty("searchMs", plan.searchMillis());
        summary.add("start", position(plan.startX(), plan.startY(), plan.startZ()));
        List<PathNode> nodes = plan.nodes();
        if (!nodes.isEmpty()) {
            PathNode last = nodes.getLast();
            summary.add("end", position(last.x(), last.y(), last.z()));
        }
        Map<PathMove, Integer> countsByMove = new EnumMap<>(PathMove.class);
        for (PathNode node : nodes) {
            countsByMove.merge(node.move(), 1, Integer::sum);
        }
        JsonObject moves = new JsonObject();
        countsByMove.forEach((move, count) -> moves.addProperty(move.jsonName(), count));
        summary.add("moves", moves);
        summary.add("waypoints", waypoints(plan));
        if (includeNodes) {
            JsonArray listed = new JsonArray();
            for (int index = 0; index < Math.min(nodes.size(), MAX_LISTED_NODES); index++) {
                listed.add(node(nodes.get(index)));
            }
            summary.add("nodes", listed);
        }
        return summary;
    }

    /** Nodes where the direction or the move kind changes, plus the last one: enough to draw the route. */
    private static JsonArray waypoints(PathPlan plan) {
        JsonArray waypoints = new JsonArray();
        List<PathNode> nodes = plan.nodes();
        int previousX = plan.startX();
        int previousY = plan.startY();
        int previousZ = plan.startZ();
        for (int index = 0; index < nodes.size() && waypoints.size() < MAX_WAYPOINTS; index++) {
            PathNode node = nodes.get(index);
            boolean isLast = index == nodes.size() - 1;
            if (!isLast) {
                PathNode next = nodes.get(index + 1);
                boolean sameDirection = next.x() - node.x() == node.x() - previousX
                        && next.y() - node.y() == node.y() - previousY
                        && next.z() - node.z() == node.z() - previousZ;
                if (sameDirection && next.move() == node.move()) {
                    previousX = node.x();
                    previousY = node.y();
                    previousZ = node.z();
                    continue;
                }
            }
            waypoints.add(node(node));
            previousX = node.x();
            previousY = node.y();
            previousZ = node.z();
        }
        return waypoints;
    }

    private static JsonObject node(PathNode node) {
        JsonObject json = position(node.x(), node.y(), node.z());
        json.addProperty("move", node.move().jsonName());
        return json;
    }

    private static JsonObject position(int x, int y, int z) {
        JsonObject json = new JsonObject();
        json.addProperty("x", x);
        json.addProperty("y", y);
        json.addProperty("z", z);
        return json;
    }
}
