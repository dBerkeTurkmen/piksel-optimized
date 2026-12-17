package com.pikselblok.pikselagent.motion;

import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Flies a creative/spectator (or mayfly) player along a planned 3D path with the keys a human uses: double-tap jump to
 * take off, forward/sprint toward the next waypoint, jump to rise, sneak to sink, sneak to land. Client thread only.
 */
final class FlightPilot implements MotionJobRunner.Ticker<FlightJob> {
    private static final long SEARCH_SLICE_NANOS = 8_000_000L;
    private static final int TAKEOFF_CYCLE_TICKS = 8;
    private static final int MAX_TAKEOFF_TICKS = TAKEOFF_CYCLE_TICKS * 3;
    private static final int MAX_LANDING_TICKS = 600;
    private static final int MAX_PLANS = 50;
    private static final int WAYPOINT_LOOKAHEAD = 3;
    private static final double WAYPOINT_REACHED_HORIZONTAL = 0.4;
    private static final double WAYPOINT_REACHED_VERTICAL = 0.5;
    private static final double VERTICAL_DEADBAND = 0.25;
    private static final int NO_PROGRESS_TICKS_BEFORE_REPLAN = 40;
    private static final int MAX_STUCK_REPLANS = 5;

    private final SplittableRandom random = new SplittableRandom();

    @Override
    public void tick(Minecraft minecraft, LocalPlayer player, FlightJob job, HeldKeys keys) {
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        job.lastX = player.getX();
        job.lastY = player.getY();
        job.lastZ = player.getZ();
        job.lastDistance = job.distanceFrom(player.getX(), player.getY(), player.getZ());
        Options options = minecraft.options;
        boolean flying = player.getAbilities().flying;
        if (!flying && job.phase != FlightJob.Phase.TAKEOFF && job.phase != FlightJob.Phase.LANDING) {
            job.phase = FlightJob.Phase.TAKEOFF;
            job.takeoffTicks = 0;
        }
        switch (job.phase) {
            case TAKEOFF -> takeOff(options, player, job, keys);
            case PLANNING -> plan(options, player, level, job, keys);
            case FLYING -> fly(options, player, job, keys);
            case LANDING -> land(options, player, job, keys);
        }
    }

    private static void takeOff(Options options, LocalPlayer player, FlightJob job, HeldKeys keys) {
        if (player.getAbilities().flying) {
            keys.releaseAll();
            job.phase = FlightJob.Phase.PLANNING;
            return;
        }
        if (!player.getAbilities().mayfly) {
            job.finish(MotionJob.State.FAILED, "this player cannot fly (no creative/spectator flight allowed);"
                    + " use /elytra/goto with an elytra, or /goto to walk");
            return;
        }
        if (job.takeoffTicks >= MAX_TAKEOFF_TICKS) {
            job.finish(MotionJob.State.FAILED, "flight did not start after 3 double-taps of jump");
            return;
        }
        // Press, release, press within the game's 7-tick double-tap window, then wait to see if flight started.
        int step = job.takeoffTicks++ % TAKEOFF_CYCLE_TICKS;
        keys.set(options.keyJump, step == 0 || step == 2);
    }

    private static void plan(Options options, LocalPlayer player, ClientLevel level, FlightJob job, HeldKeys keys) {
        keys.releaseAll();
        if (job.lastDistance <= job.settings.tolerance()) {
            arrive(options, player, job, keys);
            return;
        }
        if (player.isSpectator()) {
            // Spectators pass through blocks: one straight leg to the target.
            FlightJob.Settings settings = job.settings;
            job.acceptPlan(new FlightPlan(
                    List.of(new FlightWaypoint(settings.targetX(), settings.targetY(), settings.targetZ())), true,
                    "spectator_direct", 0, 0));
            job.phase = FlightJob.Phase.FLYING;
            return;
        }
        FlightSearch search = job.search;
        if (search == null) {
            if (job.planCount >= MAX_PLANS) {
                job.finish(MotionJob.State.FAILED, "gave up after " + MAX_PLANS + " flight plans");
                return;
            }
            FlightJob.Settings settings = job.settings;
            search = new FlightSearch(new ClientLevelFlightSpace(level), Mth.floor(player.getX()),
                    Mth.floor(player.getY() + 0.01), Mth.floor(player.getZ()), settings.targetX(),
                    settings.targetY(), settings.targetZ(), settings.tolerance(), settings.maxNodes(),
                    settings.timeBudgetMillis());
            job.search = search;
        }
        if (!search.advance(SEARCH_SLICE_NANOS)) {
            return;
        }
        job.search = null;
        FlightPlan result = search.result();
        if (result.waypoints().isEmpty()) {
            job.finish(MotionJob.State.FAILED, String.format(Locale.ROOT,
                    "no flight path: nothing reachable is closer to the target (distance %.1f, search ended: %s after"
                            + " %d nodes; unloaded chunks count as walls)",
                    result.endDistanceToGoal(), result.outcome(), result.expandedNodes()));
            return;
        }
        job.acceptPlan(result);
        job.phase = FlightJob.Phase.FLYING;
    }

    private void fly(Options options, LocalPlayer player, FlightJob job, HeldKeys keys) {
        if (job.lastDistance <= job.settings.tolerance()) {
            arrive(options, player, job, keys);
            return;
        }
        FlightPlan plan = job.plan;
        if (plan == null) {
            job.phase = FlightJob.Phase.PLANNING;
            return;
        }
        List<FlightWaypoint> waypoints = plan.waypoints();
        int lookaheadEnd = Math.min(waypoints.size(), job.nextWaypointIndex + WAYPOINT_LOOKAHEAD);
        for (int index = job.nextWaypointIndex; index < lookaheadEnd; index++) {
            if (isReached(player, waypoints.get(index))) {
                job.nextWaypointIndex = index + 1;
                job.bestDistanceToWaypoint = Double.MAX_VALUE;
                job.noProgressTicks = 0;
                job.stuckReplans = 0;
            }
        }
        if (job.nextWaypointIndex >= waypoints.size()) {
            // A partial path ended (more chunks may have loaded since), or the goal waypoint was passed: re-plan.
            job.phase = FlightJob.Phase.PLANNING;
            keys.releaseAll();
            return;
        }
        FlightWaypoint waypoint = waypoints.get(job.nextWaypointIndex);
        double dx = waypoint.x() + 0.5 - player.getX();
        double dy = waypoint.y() + 0.05 - player.getY();
        double dz = waypoint.z() + 0.5 - player.getZ();
        double progressDistance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (progressDistance < job.bestDistanceToWaypoint - 0.05) {
            job.bestDistanceToWaypoint = progressDistance;
            job.noProgressTicks = 0;
        } else if (++job.noProgressTicks >= NO_PROGRESS_TICKS_BEFORE_REPLAN && !player.isSpectator()) {
            if (++job.stuckReplans > MAX_STUCK_REPLANS) {
                job.finish(MotionJob.State.FAILED, String.format(Locale.ROOT, "stuck near %.1f %.1f %.1f",
                        player.getX(), player.getY(), player.getZ()));
            } else {
                job.phase = FlightJob.Phase.PLANNING;
                keys.releaseAll();
            }
            return;
        }
        steer(options, player, job, keys, dx, dy, dz);
    }

    private void steer(Options options, LocalPlayer player, FlightJob job, HeldKeys keys, double dx, double dy,
            double dz) {
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        AimRotation current = new AimRotation(player.getYRot(), player.getXRot());
        double desiredYaw = horizontal > 0.3 ? AimMath.rotationTowards(dx, 0, dz).yaw() : current.yaw();
        double desiredPitch = Math.max(-30, Math.min(30, AimMath.rotationTowards(dx, dy, dz).pitch() * 0.5));
        AimRotation aim = AimMath.trackStep(current, new AimRotation(desiredYaw, desiredPitch), 0.35, 20, 0, random);
        player.setYRot((float) aim.yaw());
        player.setXRot((float) aim.pitch());
        double yawError = Math.abs(AimMath.wrapDegrees(desiredYaw - aim.yaw()));
        double horizontalSpeed = player.getDeltaMovement().horizontalDistance();
        // Creative flight drifts; coast into a close waypoint instead of overshooting it.
        boolean braking = horizontal < 1.2 && horizontalSpeed > 0.3;
        boolean forward = horizontal > 0.3 && yawError < 30 && !braking;
        boolean sprint = job.settings.sprint() && forward && yawError < 10 && horizontal > 6
                && job.lastDistance > 8;
        keys.set(options.keyUp, forward);
        keys.set(options.keySprint, sprint);
        keys.set(options.keyJump, dy > VERTICAL_DEADBAND);
        keys.set(options.keyShift, dy < -VERTICAL_DEADBAND);
    }

    private static void arrive(Options options, LocalPlayer player, FlightJob job, HeldKeys keys) {
        keys.releaseAll();
        if (!job.settings.land()) {
            job.finish(MotionJob.State.ARRIVED, "within tolerance of the target, hovering");
            return;
        }
        job.phase = FlightJob.Phase.LANDING;
        land(options, player, job, keys);
    }

    private static void land(Options options, LocalPlayer player, FlightJob job, HeldKeys keys) {
        if (player.isSpectator()) {
            job.finish(MotionJob.State.ARRIVED, "within tolerance of the target; spectators cannot land, hovering");
            return;
        }
        if (!player.getAbilities().flying && player.onGround()) {
            job.finish(MotionJob.State.ARRIVED, "landed near the target");
            return;
        }
        if (++job.landingTicks > MAX_LANDING_TICKS) {
            job.finish(MotionJob.State.FAILED, "did not touch ground within 30 s of sinking (void or deep below?)");
            return;
        }
        keys.set(options.keyUp, false);
        keys.set(options.keySprint, false);
        keys.set(options.keyJump, false);
        keys.set(options.keyShift, player.getAbilities().flying);
    }

    private static boolean isReached(LocalPlayer player, FlightWaypoint waypoint) {
        double dx = waypoint.x() + 0.5 - player.getX();
        double dz = waypoint.z() + 0.5 - player.getZ();
        return dx * dx + dz * dz < WAYPOINT_REACHED_HORIZONTAL * WAYPOINT_REACHED_HORIZONTAL
                && Math.abs(waypoint.y() - player.getY()) < WAYPOINT_REACHED_VERTICAL;
    }
}
