package com.pikselblok.pikselagent.motion;

import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** /elytra/goto, /elytra/status, /elytra/cancel: best-effort elytra glides. */
public final class ElytraRoutes {
    private ElytraRoutes() {}

    public static void register(RouteTable table) {
        MotionJobRunner<ElytraJob> runner = new MotionJobRunner<>("elytra", new ElytraPilot());
        ClientTickEvents.END_CLIENT_TICK.register(runner::onEndClientTick);
        Minecraft minecraft = Minecraft.getInstance();

        table.register("/elytra/goto",
                "Glide with an equipped elytra toward x,z (best effort). Jumps and presses jump again in the air to"
                        + " open the wings (or opens them at once when already falling), then steers only by looking:"
                        + " yaw toward the target, pitch to cruise about cruiseClearance blocks above the terrain below"
                        + " and ahead (dives when too slow), glides down a slope to the landing point when close and"
                        + " pulls the nose up just above the ground to slow down. With useFireworks it fires rockets"
                        + " from the hotbar (keeps them selected) to climb or regain speed. Returns at once; poll"
                        + " /elytra/status. State arrived when it lands within tolerance, failed when it lands short."
                        + " Limits: without rockets start from a high place (a glide sinks about 1 block per 8-10"
                        + " forward); terrain is read from client heightmaps, so cave ceilings and the nether roof are"
                        + " invisible; walls are not avoided; the flare does not always prevent fall damage. Starting"
                        + " it stops any other movement job.",
                JsonSchema.object()
                        .number("x", "Target x", true)
                        .number("z", "Target z", true)
                        .integer("y", "Landing y (feet); default the terrain top at the target once loaded", false)
                        .bool("useFireworks", "Fire firework rockets from the hotbar to climb and keep speed"
                                + " (default false)", false)
                        .number("cruiseClearance", "Blocks to stay above the terrain while cruising (default 20,"
                                + " 6-100)", false)
                        .number("tolerance", "Arrived when landed within this many blocks horizontally (default 8,"
                                + " 1-64)", false)
                        .integer("timeoutMs", "Give up after this many ms (default 300000, max 3600000)", false)
                        .build(),
                false,
                request -> {
                    ElytraJob.Settings settings = new ElytraJob.Settings(
                            request.requiredDouble("x"),
                            request.requiredDouble("z"),
                            request.has("y") ? Integer.valueOf(request.requiredInt("y")) : null,
                            request.optionalBoolean("useFireworks", false),
                            SmoothLook.boundedDouble(request, "cruiseClearance", 20, 6, 100),
                            SmoothLook.boundedDouble(request, "tolerance", 8, 1, 64),
                            FlightRoutes.boundedLong(request, "timeoutMs", 300_000, 1_000, 3_600_000));
                    return ClientThread.call(() -> {
                        LocalPlayer player = minecraft.player;
                        if (player != null && !player.isFallFlying() && !ElytraPilot.hasUsableElytra(player)) {
                            throw new IllegalStateException(
                                    "no usable elytra in the chest slot: equip one first (/inventory routes)");
                        }
                        return runner.start(minecraft, new ElytraJob(runner.nextJobId(), settings));
                    });
                });
        table.register("/elytra/status",
                "Progress of an elytra job (default: the running one, else the latest): id, state"
                        + " (running/arrived/failed/cancelled, or none), reason, phase (takeoff/gliding), glidePhase"
                        + " (cruise/dive_for_speed/approach/flare), target, position, horizontalDistance,"
                        + " altitudeAboveTerrain, speedBlocksPerTick, pitchCommand, useFireworks, fireworksUsed,"
                        + " paused, elapsedMs.",
                JsonSchema.object().string("id", "Job id, e.g. \"elytra-1\" (optional)", false).build(),
                true,
                request -> {
                    String jobId = LookRoutes.optionalJobId(request);
                    return ClientThread.call(() -> runner.status(jobId));
                });
        table.register("/elytra/cancel",
                "Stop steering an elytra job. The player keeps gliding with the current look direction (it does not"
                        + " land by itself). Without id it stops the running job. Returns the job status.",
                JsonSchema.object().string("id", "Job id to cancel (optional)", false).build(),
                false,
                request -> {
                    String jobId = LookRoutes.optionalJobId(request);
                    return ClientThread.call(() -> runner.cancel(jobId));
                });
    }
}
