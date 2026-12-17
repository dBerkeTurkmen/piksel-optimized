package com.pikselblok.pikselagent.pathfinding;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.motion.MovementOwner;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/** Owns the /goto job and pending /path/plan searches. Every method runs on the client thread. */
final class PathfindingController {
    private static final int RECENT_JOB_LIMIT = 16;
    private static final int MAX_PENDING_PLANS = 4;
    /** Plan-only callers wait on the answer, so they get a bigger slice of each tick than the walker's re-plans. */
    static final long PLAN_SLICE_NANOS = 15_000_000L;

    record StartBlock(int x, int y, int z) {}

    private record PendingPlan(PathSearch search, ClientLevel level, CompletableFuture<PathPlan> answer) {}

    private final MovementKeys movementKeys = new MovementKeys();
    private final GotoExecutor executor = new GotoExecutor(movementKeys);
    private final Deque<GotoJob> recentJobs = new ArrayDeque<>();
    private final List<PendingPlan> pendingPlans = new ArrayList<>();
    private @Nullable GotoJob activeJob;
    private int nextJobNumber = 1;

    JsonObject startGoto(Minecraft minecraft, GotoJob.Settings settings) {
        return startGoto(minecraft, settings, false);
    }

    JsonObject startGoto(Minecraft minecraft, GotoJob.Settings settings, boolean landFirstWhenFlying) {
        if (minecraft.player == null || minecraft.level == null) {
            throw new IllegalStateException("no player: not in a world");
        }
        GotoJob job = new GotoJob("goto-" + nextJobNumber++, settings);
        job.landFirstWhenFlying = landFirstWhenFlying;
        GotoJob replaced = activeJob;
        if (replaced != null) {
            replaced.finish(GotoJob.State.CANCELLED, "replaced by " + job.id);
            movementKeys.releaseAll();
        }
        // Fly, elytra, ride, combat and smooth look jobs drive the same keys; only one job may own them.
        MovementOwner.claim(job.id, newOwnerJobId -> stopReplacedByOtherJob(job, newOwnerJobId));
        activeJob = job;
        recentJobs.addFirst(job);
        while (recentJobs.size() > RECENT_JOB_LIMIT) {
            recentJobs.removeLast();
        }
        tickActiveJob(minecraft);
        return job.toStatusJson();
    }

    private void stopReplacedByOtherJob(GotoJob job, String newOwnerJobId) {
        job.finish(GotoJob.State.CANCELLED, "replaced by " + newOwnerJobId);
        if (job == activeJob) {
            movementKeys.releaseAll();
            activeJob = null;
        }
    }

    JsonObject status(@Nullable String jobId) {
        GotoJob job = findJob(jobId);
        if (job == null) {
            JsonObject none = new JsonObject();
            none.addProperty("state", "none");
            none.addProperty("reason", jobId == null ? "no goto job yet" : "unknown or expired job id " + jobId);
            return none;
        }
        return job.toStatusJson();
    }

    JsonObject cancel(@Nullable String jobId) {
        GotoJob job = findJob(jobId);
        if (job == null) {
            return status(jobId);
        }
        if (job.isRunning()) {
            job.finish(GotoJob.State.CANCELLED, "cancelled by request");
            if (job == activeJob) {
                movementKeys.releaseAll();
                MovementOwner.release(job.id);
                activeJob = null;
            }
        }
        return job.toStatusJson();
    }

    CompletableFuture<PathPlan> requestPlan(Minecraft minecraft, @Nullable StartBlock startBlock, PathGoal goal,
            int maxNodes, long timeBudgetMillis) {
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            throw new IllegalStateException("no player: not in a world");
        }
        if (pendingPlans.size() >= MAX_PENDING_PLANS) {
            throw new IllegalStateException("already " + MAX_PENDING_PLANS + " plans running; retry shortly");
        }
        ClientLevelPathWorld world = new ClientLevelPathWorld(level);
        int startX;
        int startY;
        int startZ;
        if (startBlock != null) {
            startX = startBlock.x();
            startY = startBlock.y();
            startZ = startBlock.z();
        } else {
            startX = Mth.floor(player.getX());
            startZ = Mth.floor(player.getZ());
            startY = GotoExecutor.feetBlockY(world, startX, player.getY(), startZ);
        }
        PathSearch search = new PathSearch(world, startX, startY, startZ, goal, maxNodes, timeBudgetMillis);
        CompletableFuture<PathPlan> answer = new CompletableFuture<>();
        pendingPlans.add(new PendingPlan(search, level, answer));
        return answer;
    }

    void onEndClientTick(Minecraft minecraft) {
        tickActiveJob(minecraft);
        advancePendingPlans(minecraft);
    }

    private void tickActiveJob(Minecraft minecraft) {
        GotoJob job = activeJob;
        if (job == null) {
            return;
        }
        executor.tick(minecraft, job);
        if (!job.isRunning()) {
            movementKeys.releaseAll();
            MovementOwner.release(job.id);
            activeJob = null;
        }
    }

    private void advancePendingPlans(Minecraft minecraft) {
        Iterator<PendingPlan> iterator = pendingPlans.iterator();
        while (iterator.hasNext()) {
            PendingPlan pending = iterator.next();
            if (minecraft.level != pending.level()) {
                pending.answer().completeExceptionally(new IllegalStateException("world changed during the search"));
                iterator.remove();
            } else if (pending.answer().isDone()) {
                // The waiting HTTP worker gave up and cancelled the answer.
                iterator.remove();
            } else if (pending.search().advance(PLAN_SLICE_NANOS)) {
                pending.answer().complete(pending.search().result());
                iterator.remove();
            }
        }
    }

    private @Nullable GotoJob findJob(@Nullable String jobId) {
        if (jobId == null) {
            return activeJob != null ? activeJob : recentJobs.peekFirst();
        }
        for (GotoJob job : recentJobs) {
            if (job.id.equals(jobId)) {
                return job;
            }
        }
        return null;
    }
}
