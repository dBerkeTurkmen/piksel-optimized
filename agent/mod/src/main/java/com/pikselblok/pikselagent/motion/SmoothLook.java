package com.pikselblok.pikselagent.motion;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import java.util.Locale;
import java.util.SplittableRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Smooth /look turns. Static because CoreRoutes' /look (registered before this package) starts them too; the tick
 * hook is registered by {@link LookRoutes}. Rotation is applied once per client tick, which is also all the server
 * ever sees.
 */
public final class SmoothLook {
    static final MotionJobRunner<LookJob> RUNNER = new MotionJobRunner<>("look", SmoothLook::tick);
    private static final double ENTITY_SEARCH_RADIUS = 64;
    private static final long MAX_DURATION_MILLIS = 10_000;
    private static final SplittableRandom RANDOM = new SplittableRandom();

    private SmoothLook() {}

    /** The optional timing fields shared by /look and /look/at. */
    public static JsonSchema addTimingSchema(JsonSchema schema) {
        return schema
                .integer("durationMs", "Turn smoothly over this many ms with an eased curve instead of snapping"
                        + " (1-10000; one step per 50 ms tick). Returns at once with a job; poll /look/status", false)
                .number("overshoot", "Smooth turns only: pass the target by this fraction of the turn and settle"
                        + " back (0-0.2, default 0)", false)
                .number("jitter", "Smooth turns only: hand tremor in degrees, fading out before the end (0-3,"
                        + " default 0)", false)
                .number("maxDegreesPerTick", "Smooth turns only: speed cap; a capped turn takes longer than"
                        + " durationMs (1-180, default 45)", false);
    }

    /** Starts a smooth turn to a fixed rotation; called by CoreRoutes' /look when durationMs is given. */
    public static JsonObject startRotation(ApiRequest request, double yaw, double pitch) {
        LookJob.Settings settings = settingsFrom(request);
        return ClientThread.call(() -> start(Minecraft.getInstance(), settings, new AimRotation(yaw, pitch), null,
                null, String.format(Locale.ROOT, "rotation yaw=%.1f pitch=%.1f", yaw, pitch)));
    }

    /** Stops a running smooth turn so an instant /look is not overridden by it next tick. */
    public static void cancelRunningForInstantLook() {
        ClientThread.call(() -> RUNNER.cancel(null));
    }

    static JsonObject startAtPoint(ApiRequest request, Vec3 point) {
        LookJob.Settings settings = settingsFrom(request);
        return ClientThread.call(() -> {
            LocalPlayer player = requirePlayer(Minecraft.getInstance());
            return start(Minecraft.getInstance(), settings, towards(player, point), point, null,
                    String.format(Locale.ROOT, "point %.2f %.2f %.2f", point.x, point.y, point.z));
        });
    }

    static JsonObject startAtEntity(ApiRequest request, AgentEntitySelector selector) {
        LookJob.Settings settings = settingsFrom(request);
        return ClientThread.call(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = requirePlayer(minecraft);
            ClientLevel level = minecraft.level;
            if (level == null) {
                throw new IllegalStateException("no player: not in a world");
            }
            Entity entity = selector.requireNearest(level, player, ENTITY_SEARCH_RADIUS);
            return start(minecraft, settings, towards(player, entity.getBoundingBox().getCenter()), null,
                    entity.getId(), "entity " + entity.getId() + " " + AgentEntitySelector.typeId(entity));
        });
    }

    private static JsonObject start(Minecraft minecraft, LookJob.Settings settings, AimRotation target,
            @Nullable Vec3 point, @Nullable Integer entityId, String description) {
        LocalPlayer player = requirePlayer(minecraft);
        AimRotation current = new AimRotation(player.getYRot(), player.getXRot());
        SmoothAimPlan plan = new SmoothAimPlan(current, target, settings.durationTicks(), settings.overshoot(),
                settings.jitterDegrees(), settings.maxDegreesPerTick(), RANDOM.split());
        return RUNNER.start(minecraft, new LookJob(RUNNER.nextJobId(), settings, plan, point, entityId, description));
    }

    private static void tick(Minecraft minecraft, LocalPlayer player, LookJob job, HeldKeys keys) {
        if (job.point != null) {
            job.plan.retarget(towards(player, job.point));
        } else if (job.entityId != null) {
            ClientLevel level = minecraft.level;
            Entity entity = level == null ? null : level.getEntity(job.entityId);
            if (entity == null || !entity.isAlive()) {
                job.finish(MotionJob.State.FAILED, "target entity is gone");
                return;
            }
            job.plan.retarget(towards(player, entity.getBoundingBox().getCenter()));
        }
        AimRotation next = job.plan.next();
        player.setYRot((float) next.yaw());
        player.setXRot((float) next.pitch());
        if (job.plan.isFinished()) {
            job.finish(MotionJob.State.DONE, "reached the target rotation");
        }
    }

    static AimRotation towards(LocalPlayer player, Vec3 point) {
        Vec3 eye = player.getEyePosition();
        return AimMath.rotationTowards(point.x - eye.x, point.y - eye.y, point.z - eye.z);
    }

    private static LookJob.Settings settingsFrom(ApiRequest request) {
        long durationMillis = request.optionalLong("durationMs", 300);
        if (durationMillis < 1 || durationMillis > MAX_DURATION_MILLIS) {
            throw new IllegalArgumentException("durationMs must be 1-" + MAX_DURATION_MILLIS);
        }
        double overshoot = boundedDouble(request, "overshoot", 0, 0, 0.2);
        double jitter = boundedDouble(request, "jitter", 0, 0, 3);
        double maxDegreesPerTick = boundedDouble(request, "maxDegreesPerTick", 45, 1, 180);
        int durationTicks = (int) Math.max(1, Math.round(durationMillis / 50.0));
        return new LookJob.Settings(durationTicks, overshoot, jitter, maxDegreesPerTick);
    }

    static double boundedDouble(ApiRequest request, String name, double fallback, double minimum, double maximum) {
        double value = request.optionalDouble(name, fallback);
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(name + " must be " + minimum + "-" + maximum);
        }
        return value;
    }

    private static LocalPlayer requirePlayer(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            throw new IllegalStateException("no player: not in a world");
        }
        return player;
    }
}
