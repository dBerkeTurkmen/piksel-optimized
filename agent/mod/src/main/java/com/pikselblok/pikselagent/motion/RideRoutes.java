package com.pikselblok.pikselagent.motion;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** /ride/goto, /ride/status, /ride/cancel, /ride/mount, /ride/dismount. */
public final class RideRoutes {
    private static final double MOUNT_SEARCH_RADIUS = 16;

    private RideRoutes() {}

    public static void register(RouteTable table) {
        MotionJobRunner<RideJob> runner = new MotionJobRunner<>("ride", new RidePilot());
        ClientTickEvents.END_CLIENT_TICK.register(runner::onEndClientTick);
        Minecraft minecraft = Minecraft.getInstance();

        table.register("/ride/goto",
                "Steer the vehicle the player rides toward x,z and stop there. Boats: left/right turn keys with"
                        + " forward, coasting and braking into the target. Horses, donkeys, mules, camels: rider looks"
                        + " toward the target and holds forward; when blocked on the ground it charges and releases the"
                        + " jump key (clears fences; 1-block steps are climbed anyway). Pigs/striders: hold a carrot /"
                        + " warped fungus on a stick; they follow the look. Straight line only: no pathfinding around"
                        + " obstacles; fails after 8 s without progress. Returns at once; poll /ride/status. Starting"
                        + " it stops any other movement job. Mount first with /ride/mount.",
                JsonSchema.object()
                        .number("x", "Target x", true)
                        .number("z", "Target z", true)
                        .number("tolerance", "Arrived within this many blocks horizontally (default 2, 0.5-32)",
                                false)
                        .integer("timeoutMs", "Give up after this many ms (default 300000, max 3600000)", false)
                        .build(),
                false,
                request -> {
                    RideJob.Settings settings = new RideJob.Settings(RideJob.Mode.GOTO,
                            request.requiredDouble("x"), request.requiredDouble("z"),
                            SmoothLook.boundedDouble(request, "tolerance", 2, 0.5, 32),
                            FlightRoutes.boundedLong(request, "timeoutMs", 300_000, 1_000, 3_600_000));
                    return ClientThread.call(() -> {
                        requireRiding(minecraft);
                        return runner.start(minecraft, new RideJob(runner.nextJobId(), settings));
                    });
                });
        table.register("/ride/status",
                "Progress of a ride job (default: the running one, else the latest): id, state"
                        + " (running/arrived/done/failed/cancelled, or none), reason, mode (goto/dismount), vehicle,"
                        + " target, tolerance, vehiclePosition, distance, speedBlocksPerTick, jumps, paused,"
                        + " elapsedMs. Whether the player rides at all is in /state.",
                JsonSchema.object().string("id", "Job id, e.g. \"ride-1\" (optional)", false).build(),
                true,
                request -> {
                    String jobId = LookRoutes.optionalJobId(request);
                    return ClientThread.call(() -> runner.status(jobId));
                });
        table.register("/ride/cancel",
                "Stop a ride job and release the keys (the vehicle may coast). Without id it stops the running"
                        + " job. Returns the job status.",
                JsonSchema.object().string("id", "Job id to cancel (optional)", false).build(),
                false,
                request -> {
                    String jobId = LookRoutes.optionalJobId(request);
                    return ClientThread.call(() -> runner.cancel(jobId));
                });
        table.register("/ride/mount",
                "Mount the nearest matching entity within reach by right-clicking it with the main hand (the player"
                        + " turns to it first), e.g. types:\"horse\" or \"oak_boat\", or entityId. Horses must be tamed"
                        + " and saddled to steer; an empty hand avoids feeding or using items on it. Returns the"
                        + " target, the interaction result and ridingNow (often false for a tick until the server"
                        + " confirms; check /state).",
                AgentEntitySelector.addSchema(JsonSchema.object()).build(),
                false,
                request -> {
                    AgentEntitySelector selector = AgentEntitySelector.fromRequest(request);
                    return ClientThread.call(() -> mount(minecraft, selector));
                });
        table.register("/ride/dismount",
                "Get off the current vehicle by holding sneak for a few ticks, as a player does. Returns at once"
                        + " with a job (state done once off); poll /ride/status. Fails if not riding.",
                JsonSchema.empty(),
                false,
                request -> ClientThread.call(() -> {
                    requireRiding(minecraft);
                    RideJob.Settings settings = new RideJob.Settings(RideJob.Mode.DISMOUNT, 0, 0, 0, 5_000);
                    return runner.start(minecraft, new RideJob(runner.nextJobId(), settings));
                }));
    }

    private static void requireRiding(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player != null && player.getVehicle() == null) {
            throw new IllegalStateException("not riding anything; mount first with /ride/mount");
        }
    }

    private static JsonObject mount(Minecraft minecraft, AgentEntitySelector selector) {
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (player == null || level == null || gameMode == null) {
            throw new IllegalStateException("no player: not in a world");
        }
        Entity target = selector.requireNearest(level, player, MOUNT_SEARCH_RADIUS);
        if (!player.isWithinEntityInteractionRange(target, 0)) {
            throw new IllegalStateException(String.format(Locale.ROOT, "nearest match %s (id %d) is %.1f blocks"
                    + " away, out of reach; walk closer first", AgentEntitySelector.typeId(target), target.getId(),
                    player.distanceTo(target)));
        }
        Vec3 point = target.getBoundingBox().getCenter();
        AimRotation aim = SmoothLook.towards(player, point);
        player.setYRot((float) aim.yaw());
        player.setXRot((float) aim.pitch());
        InteractionResult result = GameVersionBridge.interactWithEntity(
                gameMode, player, target, new EntityHitResult(target, point), InteractionHand.MAIN_HAND);
        JsonObject json = new JsonObject();
        json.add("target", AgentEntitySelector.describe(target, player));
        json.addProperty("result", result.getClass().getSimpleName());
        json.addProperty("consumed", result.consumesAction());
        json.addProperty("ridingNow", player.getVehicle() == target);
        return json;
    }
}
