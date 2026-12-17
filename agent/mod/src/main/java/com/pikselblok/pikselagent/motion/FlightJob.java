package com.pikselblok.pikselagent.motion;

import com.google.gson.JsonObject;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** One /fly/goto request and its progress. Client thread only. */
final class FlightJob extends MotionJob {
    enum Phase {
        TAKEOFF,
        PLANNING,
        FLYING,
        LANDING
    }

    record Settings(int targetX, int targetY, int targetZ, double tolerance, boolean land, boolean sprint,
            int maxNodes, long timeBudgetMillis, long timeoutMillis) {
        double targetCentreX() {
            return targetX + 0.5;
        }

        double targetCentreZ() {
            return targetZ + 0.5;
        }
    }

    final Settings settings;
    Phase phase = Phase.TAKEOFF;
    int takeoffTicks;
    int landingTicks;
    @Nullable FlightSearch search;
    @Nullable FlightPlan plan;
    int nextWaypointIndex;
    int planCount;
    int stuckReplans;
    int noProgressTicks;
    double bestDistanceToWaypoint = Double.MAX_VALUE;
    double lastX;
    double lastY;
    double lastZ;
    double lastDistance;

    FlightJob(String id, Settings settings) {
        super(id, settings.timeoutMillis());
        this.settings = settings;
    }

    double distanceFrom(double x, double y, double z) {
        double dx = settings.targetCentreX() - x;
        double dy = settings.targetY() - y;
        double dz = settings.targetCentreZ() - z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    void acceptPlan(FlightPlan newPlan) {
        plan = newPlan;
        planCount++;
        nextWaypointIndex = 0;
        bestDistanceToWaypoint = Double.MAX_VALUE;
        noProgressTicks = 0;
    }

    @Override
    protected void addDetails(JsonObject status) {
        status.addProperty("phase", phase.name().toLowerCase(Locale.ROOT));
        JsonObject target = new JsonObject();
        target.addProperty("x", settings.targetX());
        target.addProperty("y", settings.targetY());
        target.addProperty("z", settings.targetZ());
        status.add("target", target);
        status.addProperty("tolerance", settings.tolerance());
        status.addProperty("land", settings.land());
        JsonObject position = new JsonObject();
        position.addProperty("x", roundToHundredths(lastX));
        position.addProperty("y", roundToHundredths(lastY));
        position.addProperty("z", roundToHundredths(lastZ));
        status.add("position", position);
        status.addProperty("distance", roundToHundredths(lastDistance));
        FlightPlan currentPlan = plan;
        if (currentPlan != null) {
            status.addProperty("waypoints", currentPlan.waypoints().size());
            status.addProperty("remainingWaypoints",
                    Math.max(0, currentPlan.waypoints().size() - nextWaypointIndex));
            status.addProperty("pathReachesGoal", currentPlan.reachesGoal());
            status.addProperty("lastSearchOutcome", currentPlan.outcome());
        }
        status.addProperty("plans", planCount);
    }
}
