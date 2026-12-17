package com.pikselblok.pikselagent.motion;

import com.google.gson.JsonObject;
import java.util.Locale;

/** One /ride/goto or /ride/dismount request and its progress. Client thread only. */
final class RideJob extends MotionJob {
    enum Mode {
        GOTO,
        DISMOUNT
    }

    record Settings(Mode mode, double targetX, double targetZ, double tolerance, long timeoutMillis) {}

    final Settings settings;
    String vehicleDescription = "none";
    double lastVehicleYaw = Double.NaN;
    RideSteering.JumpCharge jumpCharge = RideSteering.JumpCharge.IDLE;
    int jumps;
    int dismountTicks;
    double bestDistance = Double.MAX_VALUE;
    int noProgressTicks;
    double lastX;
    double lastZ;
    double lastDistance;
    double lastSpeed;

    RideJob(String id, Settings settings) {
        super(id, settings.timeoutMillis());
        this.settings = settings;
    }

    @Override
    protected void addDetails(JsonObject status) {
        status.addProperty("mode", settings.mode().name().toLowerCase(Locale.ROOT));
        status.addProperty("vehicle", vehicleDescription);
        if (settings.mode() == Mode.GOTO) {
            JsonObject target = new JsonObject();
            target.addProperty("x", settings.targetX());
            target.addProperty("z", settings.targetZ());
            status.add("target", target);
            status.addProperty("tolerance", settings.tolerance());
            JsonObject position = new JsonObject();
            position.addProperty("x", roundToHundredths(lastX));
            position.addProperty("z", roundToHundredths(lastZ));
            status.add("vehiclePosition", position);
            status.addProperty("distance", roundToHundredths(lastDistance));
            status.addProperty("speedBlocksPerTick", roundToHundredths(lastSpeed));
            status.addProperty("jumps", jumps);
        }
    }
}
