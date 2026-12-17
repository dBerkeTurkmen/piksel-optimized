package com.pikselblok.pikselagent.construction;

import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The SELECT step of a build: settles cells that are already right or cannot be built, then starts the first ready
 * cell in reach (break, repeat click or placement), else walks towards the first ready cell in build order.
 */
final class BuildSelector {
    private static final int READY_WINDOW = 256;
    private static final int SIMULATIONS_PER_TICK = 4;
    private static final int FEASIBILITY_CHECKS_PER_TICK = 2;

    private final BuildWalker walker;

    BuildSelector(BuildWalker walker) {
        this.walker = walker;
    }

    void select(LocalPlayer player, ClientLevel level, BuildJob job) {
        // The walker plans ground moves only; in creative drop out of flight first, then wait to land.
        if (player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
            return;
        }
        if (!player.onGround() && !player.isInWater()) {
            return;
        }
        Vec3 eye = player.getEyePosition();
        double reach = player.blockInteractionRange() - 0.05;
        int simulations = 0;
        BuildTarget focus = job.focus;
        job.focus = null;
        if (focus != null && focus.isPending()) {
            BuildWorldChecks.Readiness readiness = settle(level, job, focus);
            if (isActionable(readiness)) {
                simulations++;
                if (tryStart(player, level, job, focus, readiness, eye, reach)) {
                    return;
                }
            }
        }
        BuildTarget firstReady = null;
        int readySeen = 0;
        int feasibilityChecks = 0;
        boolean checksLeftOver = false;
        advanceFirstPending(job);
        List<BuildTarget> order = job.order;
        for (int index = job.firstPendingIndex; index < order.size(); index++) {
            BuildTarget target = order.get(index);
            if (!target.isPending() || target.impossibleAtPlacedCount == job.placed) {
                continue;
            }
            BuildWorldChecks.Readiness readiness = settle(level, job, target);
            if (!isActionable(readiness)) {
                continue;
            }
            boolean nearby = eye.distanceTo(Vec3.atCenterOf(target.position)) <= reach + 1.0;
            if (nearby && simulations < SIMULATIONS_PER_TICK) {
                simulations++;
                if (tryStart(player, level, job, target, readiness, eye, reach)) {
                    return;
                }
            }
            if (firstReady == null && readiness == BuildWorldChecks.Readiness.PLACE) {
                // A cell can have neighbours yet none that gives its state (a log whose axis needs a side block
                // placed later): defer it until something new is placed instead of walking around it in vain.
                if (feasibilityChecks >= FEASIBILITY_CHECKS_PER_TICK) {
                    checksLeftOver = true;
                    break;
                }
                feasibilityChecks++;
                if (!PlacementSimulator.isPossibleFromAnywhere(level, player, target, target.firstClickText)) {
                    target.impossibleAtPlacedCount = job.placed;
                    continue;
                }
            }
            if (firstReady == null) {
                firstReady = target;
            }
            if (++readySeen >= READY_WINDOW) {
                break;
            }
        }
        if (job.pendingCount() == 0) {
            job.finalCheck = BuildFinalCheck.run(level, job);
            job.finish(BuildJob.State.FINISHED, job.failed + job.skipped == 0
                    ? "every block is in place"
                    : "done; " + job.failed + " failed and " + job.skipped + " skipped, see errors");
            return;
        }
        if (firstReady == null) {
            if (checksLeftOver) {
                return;
            }
            for (BuildTarget target : order) {
                if (target.isPending()) {
                    job.markFailed(target, BuildTarget.Status.FAILED, target.impossibleAtPlacedCount == job.placed
                            ? "no neighbour face and look direction gives this state"
                            : "nothing to place it against (no solid neighbour, gravity block over air, or unloaded)");
                }
            }
            return;
        }
        walkTowards(player, level, job, firstReady);
    }

    void stopForMissingMaterials(LocalPlayer player, BuildJob job, BuildTarget target) {
        job.missingMaterials = MaterialTally.missingOnly(MaterialTally.tally(
                BuildWorldChecks.itemsStillNeeded(job.level, job.order), BuildInventory.counts(player), false));
        job.enterPhase(BuildJob.Phase.SELECT);
        job.state = BuildJob.State.MISSING_MATERIALS;
        job.reason = "out of " + target.itemId + "; get the missingMaterials, then /build/resume";
    }

    private static boolean isActionable(BuildWorldChecks.Readiness readiness) {
        return readiness == BuildWorldChecks.Readiness.PLACE || readiness == BuildWorldChecks.Readiness.STACK_CLICK
                || readiness == BuildWorldChecks.Readiness.BREAK;
    }

    /** Marks complete and occupied cells, returns the readiness of the rest. */
    private static BuildWorldChecks.Readiness settle(ClientLevel level, BuildJob job, BuildTarget target) {
        BuildWorldChecks.Readiness readiness = BuildWorldChecks.readiness(level, target, job.plan.replace());
        if (readiness == BuildWorldChecks.Readiness.COMPLETE) {
            job.markDone(target, target.placeAttempts > 0 || target.stackClicks > 0);
        } else if (readiness == BuildWorldChecks.Readiness.OCCUPIED) {
            job.markFailed(target, BuildTarget.Status.SKIPPED, "occupied by "
                    + BuildStates.text(level.getBlockState(target.position)).format() + "; pass replace:true to break it");
        }
        return readiness;
    }

    private static boolean tryStart(LocalPlayer player, ClientLevel level, BuildJob job, BuildTarget target,
            BuildWorldChecks.Readiness readiness, Vec3 eye, double reach) {
        switch (readiness) {
            case BREAK -> {
                if (eye.distanceTo(Vec3.atCenterOf(target.position)) > reach) {
                    return false;
                }
                begin(job, target, null, false);
                job.enterPhase(BuildJob.Phase.BREAK);
                return true;
            }
            case STACK_CLICK -> {
                PlacementSimulator.Click click = PlacementSimulator.stackClick(level, target.position, eye, reach);
                if (click == null) {
                    return false;
                }
                begin(job, target, click, true);
                job.enterPhase(BuildJob.Phase.AIM);
                return true;
            }
            case PLACE -> {
                PlacementSimulator.Click click =
                        PlacementSimulator.find(level, player, target, target.firstClickText, eye, reach);
                if (click == null) {
                    return false;
                }
                begin(job, target, click, false);
                job.enterPhase(BuildJob.Phase.AIM);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static void begin(BuildJob job, BuildTarget target, PlacementSimulator.@Nullable Click click,
            boolean stackClick) {
        job.current = target;
        job.click = click;
        job.stackClick = stackClick;
        if (job.walkTarget == target) {
            job.walkTarget = null;
        }
    }

    private void walkTowards(LocalPlayer player, ClientLevel level, BuildJob job, BuildTarget target) {
        if (job.walkTarget == target) {
            job.standSpotIndex++;
        } else {
            job.walkTarget = target;
            job.standSpots = BuildWalker.standSpots(level, player, job, target);
            job.standSpotIndex = 0;
        }
        if (job.standSpotIndex >= job.standSpots.size()) {
            job.walkTarget = null;
            job.markFailed(target, BuildTarget.Status.FAILED, job.standSpots.isEmpty()
                    ? "no free spot to stand within reach (would need scaffolding)"
                    : "could not place it from any of " + job.standSpots.size() + " stand spots"
                            + (job.lastWalkProblem == null ? "" : " (last walk: " + job.lastWalkProblem + ")"));
            return;
        }
        try {
            job.gotoId = walker.start(job.standSpots.get(job.standSpotIndex));
            job.enterPhase(BuildJob.Phase.WALK);
        } catch (IllegalStateException | IllegalArgumentException exception) {
            job.lastWalkProblem = String.valueOf(exception.getMessage());
        }
    }

    private static void advanceFirstPending(BuildJob job) {
        while (job.firstPendingIndex < job.order.size() && !job.order.get(job.firstPendingIndex).isPending()) {
            job.firstPendingIndex++;
        }
    }
}
