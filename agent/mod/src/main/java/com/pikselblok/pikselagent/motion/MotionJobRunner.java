package com.pikselblok.pikselagent.motion;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Runs one feature's jobs the way /goto runs its own: start returns at once, the job ticks at the end of every client
 * tick, status and cancel look it up by id (last 16 kept). Starting claims {@link MovementOwner}, which stops any other
 * movement job. Keys are released whenever a job stops. Pauses (keys up) while a screen is open. Client thread only.
 */
public final class MotionJobRunner<J extends MotionJob> {
    @FunctionalInterface
    public interface Ticker<J extends MotionJob> {
        /** One tick of a running, unpaused job with a live player; finish the job to stop it. */
        void tick(Minecraft minecraft, LocalPlayer player, J job, HeldKeys keys);
    }

    private static final int RECENT_JOB_LIMIT = 16;

    private final String kind;
    private final Ticker<J> ticker;
    private final HeldKeys keys = new HeldKeys();
    private final Deque<J> recentJobs = new ArrayDeque<>();
    private @Nullable J activeJob;
    private int nextJobNumber = 1;

    public MotionJobRunner(String kind, Ticker<J> ticker) {
        this.kind = kind;
        this.ticker = ticker;
    }

    public String nextJobId() {
        return kind + "-" + nextJobNumber++;
    }

    public JsonObject start(Minecraft minecraft, J job) {
        if (minecraft.player == null || minecraft.level == null) {
            throw new IllegalStateException("no player: not in a world");
        }
        MovementOwner.claim(job.id(), newOwnerJobId -> stopReplaced(job, newOwnerJobId));
        activeJob = job;
        recentJobs.addFirst(job);
        while (recentJobs.size() > RECENT_JOB_LIMIT) {
            recentJobs.removeLast();
        }
        tickActiveJob(minecraft);
        return job.statusJson();
    }

    public JsonObject status(@Nullable String jobId) {
        J job = findJob(jobId);
        return job == null ? none(jobId) : job.statusJson();
    }

    public JsonObject cancel(@Nullable String jobId) {
        J job = findJob(jobId);
        if (job == null) {
            return none(jobId);
        }
        if (job.isRunning()) {
            job.finish(MotionJob.State.CANCELLED, "cancelled by request");
            if (job == activeJob) {
                stopActive(job);
            }
        }
        return job.statusJson();
    }

    public void onEndClientTick(Minecraft minecraft) {
        tickActiveJob(minecraft);
    }

    private void tickActiveJob(Minecraft minecraft) {
        J job = activeJob;
        if (job == null) {
            return;
        }
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            job.finish(MotionJob.State.FAILED, "left the world or disconnected");
        } else if (player.isDeadOrDying()) {
            job.finish(MotionJob.State.FAILED, "player died");
        } else if (job.elapsedMillis() > job.timeoutMillis()) {
            job.finish(MotionJob.State.FAILED, "timed out after " + job.timeoutMillis() + " ms");
        } else if (GameVersionBridge.currentScreen(minecraft) != null) {
            job.setPaused(true);
            keys.releaseAll();
            return;
        } else {
            job.setPaused(false);
            job.countTick();
            ticker.tick(minecraft, player, job, keys);
        }
        if (!job.isRunning()) {
            stopActive(job);
        }
    }

    private void stopReplaced(J job, String newOwnerJobId) {
        if (job.isRunning()) {
            job.finish(MotionJob.State.CANCELLED, "replaced by " + newOwnerJobId);
        }
        if (job == activeJob) {
            keys.releaseAll();
            activeJob = null;
        }
    }

    private void stopActive(J job) {
        keys.releaseAll();
        MovementOwner.release(job.id());
        activeJob = null;
    }

    private @Nullable J findJob(@Nullable String jobId) {
        if (jobId == null) {
            return activeJob != null ? activeJob : recentJobs.peekFirst();
        }
        for (J job : recentJobs) {
            if (job.id().equals(jobId)) {
                return job;
            }
        }
        return null;
    }

    private JsonObject none(@Nullable String jobId) {
        JsonObject none = new JsonObject();
        none.addProperty("state", "none");
        none.addProperty("reason", jobId == null ? "no " + kind + " job yet" : "unknown or expired job id " + jobId);
        return none;
    }
}
