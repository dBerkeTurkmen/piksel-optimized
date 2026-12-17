package com.pikselblok.pikselagent.motion;

import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

/** /fly/goto, /fly/status, /fly/cancel: creative/spectator flight to a block. */
public final class FlightRoutes {
    private FlightRoutes() {}

    public static void register(RouteTable table) {
        MotionJobRunner<FlightJob> runner = new MotionJobRunner<>("fly", new FlightPilot());
        ClientTickEvents.END_CLIENT_TICK.register(runner::onEndClientTick);
        Minecraft minecraft = Minecraft.getInstance();

        table.register("/fly/goto",
                "Fly to a block with creative/spectator flight (or a server's mayfly ability) using only keys and"
                        + " smooth turns: double-taps jump to take off, plans a 3D path through open blocks (bounded"
                        + " A*, 26 directions, no corner cutting, keeps a block of air below where it can), flies it"
                        + " with forward/sprint, jump to rise and sneak to sink, re-plans when stuck or when a partial"
                        + " path ends, and with land:true sinks with sneak until the feet touch ground. Spectators fly"
                        + " straight through blocks. Returns at once; poll /fly/status. Starting it stops any goto,"
                        + " elytra, ride, combat or smooth look job (one movement job at a time). Fails at once"
                        + " without flight permission. Unloaded chunks count as walls; pauses while a screen is open.",
                JsonSchema.object()
                        .number("x", "Target block x", true)
                        .number("y", "Target block y (feet level)", true)
                        .number("z", "Target block z", true)
                        .number("tolerance", "Arrived within this many blocks (3D) of the target block centre"
                                + " (default 1.5, 0.5-32)", false)
                        .bool("land", "Sink and land after arriving (default false: hover)", false)
                        .bool("sprint", "Sprint-fly on long straight legs (default true)", false)
                        .integer("maxNodes", "Search node limit per plan (default 60000, max 400000)", false)
                        .integer("timeBudgetMs", "Search CPU time per plan in ms (default 1500, max 5000)", false)
                        .integer("timeoutMs", "Give up after this many ms (default 300000, max 3600000)", false)
                        .build(),
                false,
                request -> {
                    FlightJob.Settings settings = new FlightJob.Settings(
                            (int) Math.floor(request.requiredDouble("x")),
                            (int) Math.floor(request.requiredDouble("y")),
                            (int) Math.floor(request.requiredDouble("z")),
                            SmoothLook.boundedDouble(request, "tolerance", 1.5, 0.5, 32),
                            request.optionalBoolean("land", false),
                            request.optionalBoolean("sprint", true),
                            (int) boundedLong(request, "maxNodes", 60_000, 1, 400_000),
                            boundedLong(request, "timeBudgetMs", 1_500, 1, 5_000),
                            boundedLong(request, "timeoutMs", 300_000, 1_000, 3_600_000));
                    return ClientThread.call(
                            () -> runner.start(minecraft, new FlightJob(runner.nextJobId(), settings)));
                });
        table.register("/fly/status",
                "Progress of a fly job (default: the running one, else the latest): id, state"
                        + " (running/arrived/failed/cancelled, or none), reason, phase (takeoff/planning/flying/"
                        + "landing), target, tolerance, land, position, distance (3D blocks to the target centre),"
                        + " waypoints, remainingWaypoints, pathReachesGoal (false = partial path), lastSearchOutcome,"
                        + " plans, paused, elapsedMs.",
                JsonSchema.object().string("id", "Job id, e.g. \"fly-1\" (optional)", false).build(),
                true,
                request -> {
                    String jobId = LookRoutes.optionalJobId(request);
                    return ClientThread.call(() -> runner.status(jobId));
                });
        table.register("/fly/cancel",
                "Stop a fly job and release the keys (the player keeps hovering if flying). Without id it stops the"
                        + " running job. Returns the job status.",
                JsonSchema.object().string("id", "Job id to cancel (optional)", false).build(),
                false,
                request -> {
                    String jobId = LookRoutes.optionalJobId(request);
                    return ClientThread.call(() -> runner.cancel(jobId));
                });
    }

    static long boundedLong(ApiRequest request, String name, long fallback, long minimum, long maximum) {
        long value = request.optionalLong(name, fallback);
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(name + " must be " + minimum + "-" + maximum);
        }
        return value;
    }
}
