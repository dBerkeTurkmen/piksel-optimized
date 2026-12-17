package com.pikselblok.pikselagent.pathfinding;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

public final class PathfindingRoutes {
    private static final double DEFAULT_TOLERANCE_BLOCKS = 1.0;
    private static final int DEFAULT_MAX_NODES = 50_000;
    private static final int MAX_MAX_NODES = 300_000;
    private static final long DEFAULT_TIME_BUDGET_MILLIS = 1_000;
    private static final long MAX_TIME_BUDGET_MILLIS = 5_000;
    private static final long DEFAULT_TIMEOUT_MILLIS = 300_000;
    private static final long MAX_TIMEOUT_MILLIS = 3_600_000;
    private static final String SEARCH_LIMITS = " Unloaded chunks count as walls; if the target is unloaded or too far"
            + " the search returns a partial path to the reachable block closest to it.";
    private static final String MOVES = " Moves: 8-direction walking without cutting corners, 1-block step-ups"
            + " (jump), drops of up to 3 blocks (more into water), swimming. Avoids lava, fire, magma, cactus, sweet"
            + " berry bushes, powder snow, cobwebs and campfires. Does not dig, place blocks, open doors or climb"
            + " ladders.";

    private PathfindingRoutes() {}

    public static void register(RouteTable table) {
        PathfindingController controller = new PathfindingController();
        ClientTickEvents.END_CLIENT_TICK.register(controller::onEndClientTick);
        Minecraft minecraft = Minecraft.getInstance();

        table.register("/goto",
                "Walk the player to a block like a human would (rotation, forward/sprint/jump keys only; no packet"
                        + " tricks). Returns at once with the job id and first status; poll /goto/status. Only one"
                        + " goto runs at a time: a new one cancels the old. Re-plans when stuck, off the path, or when"
                        + " a partial path ends (as chunks load). Pauses while any screen is open; fails on death,"
                        + " disconnect, dimension change or timeout. Keys are released whenever it stops. Walks only:"
                        + " while creative-flying it fails pointing to /fly/goto unless land:true. Starting it stops"
                        + " any fly, elytra, ride, combat or smooth look job." + MOVES + SEARCH_LIMITS,
                targetSchema()
                        .bool("sprint", "Hold sprint while walking straight (default true)", false)
                        .bool("land", "If creative-flying, sink with sneak until grounded, then walk (default false:"
                                + " fail with a hint to /fly/goto)", false)
                        .integer("timeoutMs", "Give up after this many ms (default 300000, max 3600000)", false)
                        .build(),
                false,
                request -> {
                    GotoJob.Settings settings = new GotoJob.Settings(goalFrom(request),
                            request.optionalBoolean("sprint", true), maxNodesFrom(request), timeBudgetFrom(request),
                            boundedLong(request, "timeoutMs", DEFAULT_TIMEOUT_MILLIS, 1_000, MAX_TIMEOUT_MILLIS));
                    boolean landFirstWhenFlying = request.optionalBoolean("land", false);
                    return ClientThread.call(() -> controller.startGoto(minecraft, settings, landFirstWhenFlying));
                });
        table.register("/goto/status",
                "Progress of a goto job (default: the running one, else the latest). Fields: id, state"
                        + " (running/arrived/failed/cancelled, or none if no job), reason, target, position (player"
                        + " x/y/z), distance (blocks from the player's feet block to the target), remainingNodes,"
                        + " pathNodes, pathReachesGoal (false = partial path), nextNode, paused (a screen is open),"
                        + " planning, plans (searches so far), elapsedMs. The last 16 jobs are kept.",
                JsonSchema.object().string("id", "Job id from /goto, e.g. \"goto-3\" (optional)", false).build(),
                true,
                request -> {
                    String jobId = optionalJobId(request);
                    return ClientThread.call(() -> controller.status(jobId));
                });
        table.register("/goto/cancel",
                "Stop a goto job and release the movement keys. Without id it stops the running job. Cancelling a"
                        + " finished job changes nothing. Returns the job status.",
                JsonSchema.object().string("id", "Job id to cancel (optional; default the running job)", false).build(),
                false,
                request -> {
                    String jobId = optionalJobId(request);
                    return ClientThread.call(() -> controller.cancel(jobId));
                });
        table.register("/path/plan",
                "Compute a path without moving, to check reachability and distance. Waits for the search (at most"
                        + " a few seconds; it runs a slice per client tick). Returns reachesGoal, outcome"
                        + " (reached/node_limit/time_budget/exhausted), nodeCount, lengthBlocks, cost, endDistanceToGoal,"
                        + " start, end, moves (count per kind), waypoints (turning points, max 100) and, with"
                        + " includeNodes, every node (max 2000)." + MOVES + SEARCH_LIMITS,
                targetSchema()
                        .integer("fromX", "Start block x (fromX/fromY/fromZ together; default the player's feet)",
                                false)
                        .integer("fromY", "Start block y (feet level)", false)
                        .integer("fromZ", "Start block z", false)
                        .bool("includeNodes", "List every node (default false)", false)
                        .build(),
                true,
                request -> {
                    PathGoal goal = goalFrom(request);
                    PathfindingController.StartBlock startBlock = startBlockFrom(request);
                    int maxNodes = maxNodesFrom(request);
                    long timeBudgetMillis = timeBudgetFrom(request);
                    boolean includeNodes = request.optionalBoolean("includeNodes", false);
                    CompletableFuture<PathPlan> answer = ClientThread.call(
                            () -> controller.requestPlan(minecraft, startBlock, goal, maxNodes, timeBudgetMillis));
                    return PathPlanJson.summarize(awaitPlan(answer, timeBudgetMillis), includeNodes);
                });
    }

    private static JsonSchema targetSchema() {
        return JsonSchema.object()
                .number("x", "Target block x (decimals are floored to the block)", true)
                .number("y", "Target block y at feet level (optional: without it only horizontal distance counts)",
                        false)
                .number("z", "Target block z", true)
                .number("tolerance", "Arrived when the feet block is within this many blocks of the target"
                        + " (default 1, 0 = exactly that block, max 64)", false)
                .integer("maxNodes", "Search node limit per plan (default 50000, max 300000)", false)
                .integer("timeBudgetMs", "Search CPU time limit per plan in ms (default 1000, max 5000)", false);
    }

    private static PathGoal goalFrom(ApiRequest request) {
        boolean hasY = request.has("y");
        int targetY = hasY ? (int) Math.floor(request.requiredDouble("y")) : 0;
        return new PathGoal((int) Math.floor(request.requiredDouble("x")), targetY, hasY,
                (int) Math.floor(request.requiredDouble("z")),
                request.optionalDouble("tolerance", DEFAULT_TOLERANCE_BLOCKS));
    }

    private static PathfindingController.@Nullable StartBlock startBlockFrom(ApiRequest request) {
        boolean anyGiven = request.has("fromX") || request.has("fromY") || request.has("fromZ");
        if (!anyGiven) {
            return null;
        }
        return new PathfindingController.StartBlock(request.requiredInt("fromX"), request.requiredInt("fromY"),
                request.requiredInt("fromZ"));
    }

    private static int maxNodesFrom(ApiRequest request) {
        return (int) boundedLong(request, "maxNodes", DEFAULT_MAX_NODES, 1, MAX_MAX_NODES);
    }

    private static long timeBudgetFrom(ApiRequest request) {
        return boundedLong(request, "timeBudgetMs", DEFAULT_TIME_BUDGET_MILLIS, 1, MAX_TIME_BUDGET_MILLIS);
    }

    private static long boundedLong(ApiRequest request, String name, long fallback, long minimum, long maximum) {
        long value = request.optionalLong(name, fallback);
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(name + " must be " + minimum + "-" + maximum);
        }
        return value;
    }

    private static @Nullable String optionalJobId(ApiRequest request) {
        return request.has("id") ? request.requiredString("id") : null;
    }

    /** The search spends its budget in one slice per 50 ms tick; allow double that wall time plus slack. */
    private static PathPlan awaitPlan(CompletableFuture<PathPlan> answer, long timeBudgetMillis) {
        long ticksNeeded = timeBudgetMillis / (PathfindingController.PLAN_SLICE_NANOS / 1_000_000L) + 1;
        long waitMillis = ticksNeeded * 50 * 2 + 5_000;
        try {
            return answer.get(waitMillis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            answer.cancel(false);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while planning", exception);
        } catch (TimeoutException exception) {
            answer.cancel(false);
            throw new IllegalStateException("path search did not finish in " + waitMillis + " ms (client lagging?)",
                    exception);
        } catch (ExecutionException exception) {
            if (exception.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException(String.valueOf(exception.getCause()), exception.getCause());
        }
    }
}
