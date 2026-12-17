package com.pikselblok.pikselagent.motion;

import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** One smooth turn: to a fixed rotation, a point, or an entity that may move while the turn runs. */
final class LookJob extends MotionJob {
    record Settings(int durationTicks, double overshoot, double jitterDegrees, double maxDegreesPerTick) {}

    final Settings settings;
    final SmoothAimPlan plan;
    /** Fixed point to look at, or null when the target is a rotation or an entity. */
    final @Nullable Vec3 point;
    /** Entity to look at (its bounding box centre), or null. */
    final @Nullable Integer entityId;
    final String targetDescription;

    LookJob(String id, Settings settings, SmoothAimPlan plan, @Nullable Vec3 point, @Nullable Integer entityId,
            String targetDescription) {
        // A capped turn can outlast durationMs; allow generous slack before the timeout.
        super(id, settings.durationTicks() * 50L * 4 + 10_000L);
        this.settings = settings;
        this.plan = plan;
        this.point = point;
        this.entityId = entityId;
        this.targetDescription = targetDescription;
    }

    @Override
    protected void addDetails(JsonObject status) {
        status.addProperty("target", targetDescription);
        status.addProperty("yaw", roundToHundredths(plan.current().yaw()));
        status.addProperty("pitch", roundToHundredths(plan.current().pitch()));
        status.addProperty("targetYaw", roundToHundredths(plan.target().yaw()));
        status.addProperty("targetPitch", roundToHundredths(plan.target().pitch()));
        status.addProperty("remainingDegrees", roundToHundredths(plan.remainingDegrees()));
        status.addProperty("ticks", plan.ticksElapsed());
        status.addProperty("durationTicks", plan.durationTicks());
    }
}
