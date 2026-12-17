package com.pikselblok.pikselagent.pathfinding;

import com.google.gson.JsonObject;
import java.util.Locale;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jspecify.annotations.Nullable;

/** One /goto request and its walking progress. Every field is read and written on the client thread only. */
final class GotoJob {
    enum State {
        RUNNING,
        ARRIVED,
        FAILED,
        CANCELLED;

        String jsonName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    record Settings(PathGoal goal, boolean sprint, int maxNodes, long timeBudgetMillis, long timeoutMillis) {}

    final String id;
    final Settings settings;
    final long startedAtNanos = System.nanoTime();
    State state = State.RUNNING;
    @Nullable String reason;
    long finishedAtNanos;
    boolean paused;
    /** /goto land:true: while creative-flying, sink with sneak until grounded instead of failing. */
    boolean landFirstWhenFlying;

    @Nullable ClientLevel plannedLevel;
    @Nullable PathSearch search;
    boolean searchFollowsPartialPath;
    @Nullable PathPlan plan;
    int nextNodeIndex;
    int planCount;
    int stuckReplans;
    int noProgressTicks;
    double bestDistanceToNextNode = Double.MAX_VALUE;
    double bestPartialEndDistance = Double.MAX_VALUE;
    int partialPlansWithoutProgress;

    double lastX;
    double lastY;
    double lastZ;
    int lastFeetX;
    int lastFeetY;
    int lastFeetZ;

    GotoJob(String id, Settings settings) {
        this.id = id;
        this.settings = settings;
    }

    boolean isRunning() {
        return state == State.RUNNING;
    }

    void finish(State finalState, String finalReason) {
        if (state != State.RUNNING) {
            return;
        }
        state = finalState;
        reason = finalReason;
        finishedAtNanos = System.nanoTime();
        search = null;
    }

    void rememberPosition(double x, double y, double z, int feetX, int feetY, int feetZ) {
        lastX = x;
        lastY = y;
        lastZ = z;
        lastFeetX = feetX;
        lastFeetY = feetY;
        lastFeetZ = feetZ;
    }

    long elapsedMillis() {
        long end = state == State.RUNNING ? System.nanoTime() : finishedAtNanos;
        return (end - startedAtNanos) / 1_000_000L;
    }

    JsonObject toStatusJson() {
        PathGoal goal = settings.goal();
        JsonObject status = new JsonObject();
        status.addProperty("id", id);
        status.addProperty("state", state.jsonName());
        if (reason != null) {
            status.addProperty("reason", reason);
        }
        JsonObject target = new JsonObject();
        target.addProperty("x", goal.x());
        if (goal.hasY()) {
            target.addProperty("y", goal.y());
        }
        target.addProperty("z", goal.z());
        status.add("target", target);
        status.addProperty("tolerance", goal.tolerance());
        status.addProperty("sprint", settings.sprint());
        status.addProperty("paused", paused);
        status.addProperty("planning", search != null);
        JsonObject position = new JsonObject();
        position.addProperty("x", roundToHundredths(lastX));
        position.addProperty("y", roundToHundredths(lastY));
        position.addProperty("z", roundToHundredths(lastZ));
        status.add("position", position);
        status.addProperty("distance", roundToHundredths(goal.distanceFrom(lastFeetX, lastFeetY, lastFeetZ)));
        PathPlan currentPlan = plan;
        if (currentPlan != null) {
            int remaining = Math.max(0, currentPlan.nodes().size() - nextNodeIndex);
            status.addProperty("remainingNodes", remaining);
            status.addProperty("pathNodes", currentPlan.nodes().size());
            status.addProperty("pathReachesGoal", currentPlan.reachesGoal());
            if (remaining > 0 && state == State.RUNNING) {
                PathNode next = currentPlan.nodes().get(nextNodeIndex);
                JsonObject nextNode = new JsonObject();
                nextNode.addProperty("x", next.x());
                nextNode.addProperty("y", next.y());
                nextNode.addProperty("z", next.z());
                nextNode.addProperty("move", next.move().jsonName());
                status.add("nextNode", nextNode);
            }
        }
        status.addProperty("plans", planCount);
        status.addProperty("elapsedMs", elapsedMillis());
        return status;
    }

    static double roundToHundredths(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
