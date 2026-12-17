package com.pikselblok.pikselagent.motion;

import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** /look/at, /look/status, /look/cancel; the smooth variant of /look itself lives in CoreRoutes. */
public final class LookRoutes {
    private static final String OWNERSHIP = " A smooth turn takes over rotation: it stops a running goto, fly, elytra,"
            + " ride or combat job, and starting one of those stops the turn.";

    private LookRoutes() {}

    public static void register(RouteTable table) {
        ClientTickEvents.END_CLIENT_TICK.register(SmoothLook.RUNNER::onEndClientTick);

        table.register("/look/at",
                "Turn the player smoothly to look at a point (x,y,z) or at the nearest matching entity (entityId,"
                        + " types, name; follows it if it moves during the turn). Eased ease-in-out curve over"
                        + " durationMs (default 300), optional overshoot and jitter, capped degrees per tick: no"
                        + " instant snap for anticheats to flag. Returns at once with the job status; poll"
                        + " /look/status (state done when the crosshair is on target)." + OWNERSHIP,
                SmoothLook.addTimingSchema(AgentEntitySelector.addSchema(JsonSchema.object()
                        .number("x", "Point x to look at (x, y, z together; or pick an entity instead)", false)
                        .number("y", "Point y (eye-level target: block y + 0.5 for a block centre)", false)
                        .number("z", "Point z", false)))
                        .build(),
                false,
                request -> {
                    if (request.has("x") || request.has("y") || request.has("z")) {
                        Vec3 point = new Vec3(request.requiredDouble("x"), request.requiredDouble("y"),
                                request.requiredDouble("z"));
                        return SmoothLook.startAtPoint(request, point);
                    }
                    return SmoothLook.startAtEntity(request, AgentEntitySelector.fromRequest(request));
                });
        table.register("/look/status",
                "Progress of a smooth look job (default: the running one, else the latest): id, state"
                        + " (running/done/failed/cancelled, or none), reason, target, yaw/pitch now, targetYaw,"
                        + " targetPitch, remainingDegrees, ticks, durationTicks, paused (a screen is open), elapsedMs.",
                JsonSchema.object().string("id", "Job id, e.g. \"look-2\" (optional)", false).build(),
                true,
                request -> {
                    String jobId = optionalJobId(request);
                    return ClientThread.call(() -> SmoothLook.RUNNER.status(jobId));
                });
        table.register("/look/cancel",
                "Stop a smooth look job where it is. Without id it stops the running one. Returns the job status.",
                JsonSchema.object().string("id", "Job id to cancel (optional)", false).build(),
                false,
                request -> {
                    String jobId = optionalJobId(request);
                    return ClientThread.call(() -> SmoothLook.RUNNER.cancel(jobId));
                });
    }

    static @Nullable String optionalJobId(ApiRequest request) {
        return request.has("id") ? request.requiredString("id") : null;
    }
}
