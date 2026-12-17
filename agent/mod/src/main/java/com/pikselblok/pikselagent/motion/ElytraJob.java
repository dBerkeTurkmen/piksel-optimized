package com.pikselblok.pikselagent.motion;

import com.google.gson.JsonObject;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** One /elytra/goto request and its progress. Client thread only. */
final class ElytraJob extends MotionJob {
    enum Phase {
        TAKEOFF,
        GLIDING
    }

    record Settings(double targetX, double targetZ, @Nullable Integer landingY, boolean useFireworks,
            double cruiseClearance, double tolerance, long timeoutMillis) {}

    final Settings settings;
    final GlidePitchController controller;
    Phase phase = Phase.TAKEOFF;
    int takeoffTicks;
    int lastBoostTick = -1_000;
    int fireworksUsed;
    GlidePitchController.@Nullable Phase glidePhase;
    double lastX;
    double lastY;
    double lastZ;
    double lastHorizontalDistance;
    double lastAltitude;
    double lastSpeed;
    double lastPitchCommand;

    ElytraJob(String id, Settings settings) {
        super(id, settings.timeoutMillis());
        this.settings = settings;
        this.controller = new GlidePitchController(settings.cruiseClearance());
    }

    @Override
    protected void addDetails(JsonObject status) {
        status.addProperty("phase", phase.name().toLowerCase(Locale.ROOT));
        if (glidePhase != null) {
            status.addProperty("glidePhase", glidePhase.name().toLowerCase(Locale.ROOT));
        }
        JsonObject target = new JsonObject();
        target.addProperty("x", settings.targetX());
        target.addProperty("z", settings.targetZ());
        if (settings.landingY() != null) {
            target.addProperty("y", settings.landingY());
        }
        status.add("target", target);
        JsonObject position = new JsonObject();
        position.addProperty("x", roundToHundredths(lastX));
        position.addProperty("y", roundToHundredths(lastY));
        position.addProperty("z", roundToHundredths(lastZ));
        status.add("position", position);
        status.addProperty("horizontalDistance", roundToHundredths(lastHorizontalDistance));
        status.addProperty("altitudeAboveTerrain", roundToHundredths(lastAltitude));
        status.addProperty("speedBlocksPerTick", roundToHundredths(lastSpeed));
        status.addProperty("pitchCommand", roundToHundredths(lastPitchCommand));
        status.addProperty("useFireworks", settings.useFireworks());
        status.addProperty("fireworksUsed", fireworksUsed);
    }
}
