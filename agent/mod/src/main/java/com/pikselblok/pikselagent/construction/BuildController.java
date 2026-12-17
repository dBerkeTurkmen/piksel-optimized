package com.pikselblok.pikselagent.construction;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.AgentClientMod;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;

/** Owns the build job (one at a time) and the recent finished ones. Every method runs on the client thread. */
final class BuildController {
    private static final int RECENT_JOB_LIMIT = 8;

    private final BuildExecutor executor;
    private final Deque<BuildJob> recentJobs = new ArrayDeque<>();
    private @Nullable BuildJob activeJob;
    private int nextJobNumber = 1;

    BuildController(BuildWalker walker) {
        this.executor = new BuildExecutor(walker);
    }

    JsonObject start(Minecraft minecraft, LoadedPlan plan) {
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            throw new IllegalStateException("not in a world");
        }
        List<BuildTarget> order = BuildWorldChecks.buildOrder(level, plan.targets());
        BuildJob job = new BuildJob("build-" + nextJobNumber++, plan, order, level);
        BuildJob replaced = activeJob;
        if (replaced != null && replaced.isActive()) {
            executor.halt(minecraft, replaced);
            replaced.finish(BuildJob.State.CANCELLED, "replaced by " + job.id);
        }
        activeJob = job;
        recentJobs.addFirst(job);
        while (recentJobs.size() > RECENT_JOB_LIMIT) {
            recentJobs.removeLast();
        }
        if (plan.requireAllMaterials() && !BuildInventory.hasInfiniteMaterials(player)) {
            List<MaterialTally.Line> missing = MaterialTally.missingOnly(MaterialTally.tally(
                    BuildWorldChecks.itemsStillNeeded(level, order), BuildInventory.counts(player), false));
            if (!missing.isEmpty()) {
                job.missingMaterials = missing;
                job.state = BuildJob.State.MISSING_MATERIALS;
                job.reason = "survival inventory lacks materials; get them and /build/resume, or start with"
                        + " requireAllMaterials:false to build until something runs out";
            }
        }
        return job.toStatusJson();
    }

    JsonObject status(@Nullable String jobId) {
        BuildJob job = findJob(jobId);
        if (job == null) {
            JsonObject none = new JsonObject();
            none.addProperty("state", "none");
            none.addProperty("reason", jobId == null ? "no build job yet" : "unknown or expired job id " + jobId);
            return none;
        }
        return job.toStatusJson();
    }

    JsonObject pause(Minecraft minecraft) {
        BuildJob job = requireActive();
        if (job.state == BuildJob.State.RUNNING) {
            executor.halt(minecraft, job);
            job.state = BuildJob.State.PAUSED;
            job.reason = "paused by request";
        }
        return job.toStatusJson();
    }

    JsonObject resume(Minecraft minecraft) {
        BuildJob job = requireActive();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            throw new IllegalStateException("not in a world");
        }
        if (job.state == BuildJob.State.MISSING_MATERIALS && job.plan.requireAllMaterials()
                && !BuildInventory.hasInfiniteMaterials(player)) {
            List<MaterialTally.Line> missing = MaterialTally.missingOnly(MaterialTally.tally(
                    BuildWorldChecks.itemsStillNeeded(job.level, job.order), BuildInventory.counts(player), false));
            job.missingMaterials = missing;
            if (!missing.isEmpty()) {
                job.reason = "still missing materials";
                return job.toStatusJson();
            }
        }
        job.state = BuildJob.State.RUNNING;
        job.reason = null;
        job.missingMaterials = List.of();
        job.enterPhase(BuildJob.Phase.SELECT);
        return job.toStatusJson();
    }

    JsonObject cancel(Minecraft minecraft) {
        BuildJob job = activeJob;
        if (job == null || !job.isActive()) {
            return status(null);
        }
        executor.halt(minecraft, job);
        job.finish(BuildJob.State.CANCELLED, "cancelled by request");
        return job.toStatusJson();
    }

    void onEndClientTick(Minecraft minecraft) {
        BuildJob job = activeJob;
        if (job == null) {
            return;
        }
        try {
            executor.tick(minecraft, job);
        } catch (RuntimeException exception) {
            // A tick handler that throws takes the whole game down; end the job instead.
            AgentClientMod.LOGGER.error("Build job {} failed", job.id, exception);
            executor.halt(minecraft, job);
            job.finish(BuildJob.State.FAILED, "internal error: " + exception);
        }
        if (!job.isActive()) {
            activeJob = null;
        }
    }

    private BuildJob requireActive() {
        BuildJob job = activeJob;
        if (job == null || !job.isActive()) {
            throw new IllegalStateException("no running, paused or waiting build job");
        }
        return job;
    }

    private @Nullable BuildJob findJob(@Nullable String jobId) {
        if (jobId == null) {
            return activeJob != null ? activeJob : recentJobs.peekFirst();
        }
        for (BuildJob job : recentJobs) {
            if (job.id.equals(jobId)) {
                return job;
            }
        }
        return null;
    }
}
