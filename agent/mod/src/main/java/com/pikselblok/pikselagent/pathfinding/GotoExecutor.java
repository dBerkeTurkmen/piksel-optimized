package com.pikselblok.pikselagent.pathfinding;

import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Walks the player along a planned path with the keys and mouse turns a human would use: forward, sprint, jump, and
 * sneak to sink in water. Runs once per client tick on the client thread.
 */
final class GotoExecutor {
    private static final long SEARCH_SLICE_NANOS = 8_000_000L;
    private static final double NODE_REACHED_HORIZONTAL_BLOCKS = 0.35;
    private static final int NODE_LOOKAHEAD = 3;
    private static final double OFF_PATH_HORIZONTAL_BLOCKS = 3.5;
    private static final double OFF_PATH_FALL_BLOCKS = 2.5;
    private static final double PROGRESS_EPSILON_BLOCKS = 0.05;
    private static final int NO_PROGRESS_TICKS_BEFORE_REPLAN = 40;
    private static final int BUMP_JUMP_AFTER_NO_PROGRESS_TICKS = 4;
    private static final int MAX_STUCK_REPLANS = 5;
    private static final int MAX_PARTIAL_PLANS_WITHOUT_PROGRESS = 3;
    private static final double PARTIAL_PROGRESS_MIN_BLOCKS = 1.0;
    private static final int MAX_PLANS_PER_JOB = 200;
    private static final String PARTIAL_PATH_ENDED = "partial path ended";
    private static final float YAW_EASING = 0.4f;
    private static final float MAX_YAW_STEP_DEGREES = 20f;
    private static final float MAX_PITCH_STEP_DEGREES = 6f;
    private static final float WALK_WHILE_TURNING_DEGREES = 45f;
    private static final float SPRINT_WHILE_TURNING_DEGREES = 15f;

    private final MovementKeys movementKeys;

    GotoExecutor(MovementKeys movementKeys) {
        this.movementKeys = movementKeys;
    }

    /** Feet block of a body at height y: standing on a slab or soul sand puts y just below the block above. */
    static int feetBlockY(PathWorld world, int x, double y, int z) {
        int rounded = Mth.floor(y + 0.5);
        return world.cellAt(x, rounded, z).isPassable() ? rounded : Mth.floor(y);
    }

    void tick(Minecraft minecraft, GotoJob job) {
        if (!job.isRunning()) {
            return;
        }
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            job.finish(GotoJob.State.FAILED, "left the world or disconnected");
            return;
        }
        if (player.isDeadOrDying()) {
            job.finish(GotoJob.State.FAILED, "player died");
            return;
        }
        // Walking keys do nothing useful while flying; the planner assumes ground movement.
        if (player.getAbilities().flying) {
            if (job.landFirstWhenFlying && !player.isSpectator()
                    && job.elapsedMillis() <= job.settings.timeoutMillis()) {
                movementKeys.apply(minecraft.options, false, false, false, true);
                return;
            }
            job.finish(GotoJob.State.FAILED, "player is flying (creative/spectator): /goto only walks. Use /fly/goto"
                    + " to fly there, or call /goto with land:true to sink and land first (not possible as spectator)");
            return;
        }
        if (job.plannedLevel != null && job.plannedLevel != level) {
            job.finish(GotoJob.State.FAILED, "world or dimension changed");
            return;
        }
        int feetX = Mth.floor(player.getX());
        int feetZ = Mth.floor(player.getZ());
        ClientLevelPathWorld world = new ClientLevelPathWorld(level);
        int feetY = feetBlockY(world, feetX, player.getY(), feetZ);
        job.rememberPosition(player.getX(), player.getY(), player.getZ(), feetX, feetY, feetZ);
        if (job.elapsedMillis() > job.settings.timeoutMillis()) {
            job.finish(GotoJob.State.FAILED, "timed out after " + job.settings.timeoutMillis() + " ms");
            return;
        }
        if (GameVersionBridge.currentScreen(minecraft) != null) {
            job.paused = true;
            movementKeys.releaseAll();
            return;
        }
        job.paused = false;
        if (job.settings.goal().isReachedAt(feetX, feetY, feetZ) && (player.onGround() || player.isInWater())) {
            job.finish(GotoJob.State.ARRIVED, "within tolerance of the target");
            return;
        }
        PathSearch search = job.search;
        if (search != null) {
            movementKeys.releaseAll();
            if (search.advance(SEARCH_SLICE_NANOS)) {
                job.search = null;
                acceptPlan(job, search.result());
            }
            return;
        }
        PathPlan plan = job.plan;
        if (plan == null) {
            startSearch(job, level, world, feetX, feetY, feetZ, "first plan");
            return;
        }
        follow(job, minecraft.options, player, level, world, plan, feetY);
    }

    private void follow(GotoJob job, Options options, LocalPlayer player, ClientLevel level, PathWorld world,
            PathPlan plan, int feetY) {
        List<PathNode> nodes = plan.nodes();
        int lookaheadEnd = Math.min(nodes.size(), job.nextNodeIndex + NODE_LOOKAHEAD);
        for (int index = job.nextNodeIndex; index < lookaheadEnd; index++) {
            if (isNodeReached(player, nodes.get(index))) {
                job.nextNodeIndex = index + 1;
                job.bestDistanceToNextNode = Double.MAX_VALUE;
                job.noProgressTicks = 0;
                job.stuckReplans = 0;
            }
        }
        int feetX = Mth.floor(player.getX());
        int feetZ = Mth.floor(player.getZ());
        if (job.nextNodeIndex >= nodes.size()) {
            if (plan.reachesGoal()) {
                job.finish(GotoJob.State.ARRIVED, "walked the whole path");
            } else {
                startSearch(job, level, world, feetX, feetY, feetZ, PARTIAL_PATH_ENDED);
            }
            return;
        }
        PathNode node = nodes.get(job.nextNodeIndex);
        double deltaX = node.x() + 0.5 - player.getX();
        double deltaZ = node.z() + 0.5 - player.getZ();
        double horizontalDistance = Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);
        if (horizontalDistance > OFF_PATH_HORIZONTAL_BLOCKS || player.getY() < node.y() - OFF_PATH_FALL_BLOCKS) {
            startSearch(job, level, world, feetX, feetY, feetZ, "left the path");
            return;
        }
        double progressDistance = horizontalDistance + Math.abs(player.getY() - node.y());
        if (progressDistance < job.bestDistanceToNextNode - PROGRESS_EPSILON_BLOCKS) {
            job.bestDistanceToNextNode = progressDistance;
            job.noProgressTicks = 0;
        } else if (++job.noProgressTicks >= NO_PROGRESS_TICKS_BEFORE_REPLAN) {
            if (++job.stuckReplans > MAX_STUCK_REPLANS) {
                job.finish(GotoJob.State.FAILED, String.format(Locale.ROOT,
                        "stuck near %d %d %d on the way to node %d %d %d", feetX, feetY, feetZ,
                        node.x(), node.y(), node.z()));
            } else {
                startSearch(job, level, world, feetX, feetY, feetZ, "stuck");
            }
            return;
        }
        steer(job, options, player, node, deltaX, deltaZ, horizontalDistance, feetY);
    }

    private void steer(GotoJob job, Options options, LocalPlayer player, PathNode node, double deltaX, double deltaZ,
            double horizontalDistance, int feetY) {
        float desiredYaw = (float) Math.toDegrees(Math.atan2(deltaZ, deltaX)) - 90f;
        float yawDelta = Mth.wrapDegrees(desiredYaw - player.getYRot());
        float yawStep = Math.abs(yawDelta) < 1f
                ? yawDelta
                : Math.clamp(yawDelta * YAW_EASING, -MAX_YAW_STEP_DEGREES, MAX_YAW_STEP_DEGREES);
        player.setYRot(player.getYRot() + yawStep);
        float desiredPitch = Math.clamp(
                (float) Math.toDegrees(Math.atan2(player.getEyeY() - (node.y() + 1.0), Math.max(horizontalDistance, 2.0))),
                -30f, 40f);
        float pitchDelta = desiredPitch - player.getXRot();
        player.setXRot(player.getXRot() + Math.clamp(pitchDelta * YAW_EASING, -MAX_PITCH_STEP_DEGREES,
                MAX_PITCH_STEP_DEGREES));

        float remainingYaw = Math.abs(yawDelta - yawStep);
        boolean inWater = player.isInWater();
        boolean forward = remainingYaw < WALK_WHILE_TURNING_DEGREES;
        boolean sneak = inWater && node.y() < feetY;
        boolean stepUpAhead = node.move() == PathMove.STEP_UP && node.y() > player.getY() + 0.5
                && horizontalDistance < 1.6;
        boolean bumpedIntoWall = player.horizontalCollision
                && job.noProgressTicks >= BUMP_JUMP_AFTER_NO_PROGRESS_TICKS;
        boolean jump = inWater
                ? node.y() >= feetY
                : player.onGround() && (stepUpAhead || bumpedIntoWall);
        boolean sprint = job.settings.sprint() && forward && remainingYaw < SPRINT_WHILE_TURNING_DEGREES && !sneak;
        movementKeys.apply(options, forward, sprint, jump, sneak);
    }

    private static boolean isNodeReached(LocalPlayer player, PathNode node) {
        double deltaX = node.x() + 0.5 - player.getX();
        double deltaZ = node.z() + 0.5 - player.getZ();
        return deltaX * deltaX + deltaZ * deltaZ < NODE_REACHED_HORIZONTAL_BLOCKS * NODE_REACHED_HORIZONTAL_BLOCKS
                && player.getY() > node.y() - 0.6
                && player.getY() < node.y() + 1.0;
    }

    private void startSearch(GotoJob job, ClientLevel level, PathWorld world, int feetX, int feetY, int feetZ,
            String why) {
        movementKeys.releaseAll();
        if (job.planCount >= MAX_PLANS_PER_JOB) {
            job.finish(GotoJob.State.FAILED, "gave up after " + MAX_PLANS_PER_JOB + " plans (last: " + why + ")");
            return;
        }
        GotoJob.Settings settings = job.settings;
        job.plannedLevel = level;
        job.plan = null;
        job.searchFollowsPartialPath = why.equals(PARTIAL_PATH_ENDED);
        job.search = new PathSearch(world, feetX, feetY, feetZ, settings.goal(), settings.maxNodes(),
                settings.timeBudgetMillis());
    }

    private static void acceptPlan(GotoJob job, PathPlan plan) {
        job.planCount++;
        if (plan.nodes().isEmpty()) {
            job.finish(plan.reachesGoal() ? GotoJob.State.ARRIVED : GotoJob.State.FAILED, plan.reachesGoal()
                    ? "within tolerance of the target"
                    : String.format(Locale.ROOT, "no path: nothing reachable is closer to the target (distance %.1f,"
                            + " search ended: %s after %d nodes)", plan.endDistanceToGoal(), plan.outcome(),
                            plan.expandedNodes()));
            return;
        }
        // Re-plans after getting stuck end near the old partial end, which is no sign of a dead end.
        if (!plan.reachesGoal() && job.searchFollowsPartialPath) {
            if (plan.endDistanceToGoal() > job.bestPartialEndDistance - PARTIAL_PROGRESS_MIN_BLOCKS) {
                if (++job.partialPlansWithoutProgress > MAX_PARTIAL_PLANS_WITHOUT_PROGRESS) {
                    job.finish(GotoJob.State.FAILED, String.format(Locale.ROOT,
                            "no progress toward the target; closest reachable distance %.1f (search ended: %s)",
                            plan.endDistanceToGoal(), plan.outcome()));
                    return;
                }
            } else {
                job.bestPartialEndDistance = plan.endDistanceToGoal();
                job.partialPlansWithoutProgress = 0;
            }
        }
        job.plan = plan;
        job.nextNodeIndex = 0;
        job.bestDistanceToNextNode = Double.MAX_VALUE;
        job.noProgressTicks = 0;
    }
}
