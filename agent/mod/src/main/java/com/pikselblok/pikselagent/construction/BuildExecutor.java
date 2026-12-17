package com.pikselblok.pikselagent.construction;

import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Runs a build job one client tick at a time: pick the next ready cell (see {@link BuildSelector}), walk within reach
 * via /goto, put the item in hand, turn and hold sneak for one tick so the server has the rotation and sneak state,
 * click, then check the block the server left there. A wrong block is broken and placed once more.
 */
final class BuildExecutor {
    private static final int VERIFY_MIN_TICKS = 4;
    private static final int VERIFY_MAX_TICKS = 20;
    private static final int MAX_PLACE_ATTEMPTS = 3;
    private static final int MAX_STACK_CLICKS = 8;
    private static final int MAX_BREAK_TICKS = 300;
    private static final int MAX_WALK_TICKS = 1_400;

    private final BuildWalker walker;
    private final BuildSelector selector;
    private final SneakKey sneakKey = new SneakKey();

    BuildExecutor(BuildWalker walker) {
        this.walker = walker;
        this.selector = new BuildSelector(walker);
    }

    void tick(Minecraft minecraft, BuildJob job) {
        if (job.state != BuildJob.State.RUNNING) {
            return;
        }
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (player == null || level == null || gameMode == null) {
            stop(minecraft, job, BuildJob.State.FAILED, "left the world or disconnected");
            return;
        }
        if (level != job.level) {
            stop(minecraft, job, BuildJob.State.FAILED, "world or dimension changed");
            return;
        }
        if (player.isDeadOrDying()) {
            stop(minecraft, job, BuildJob.State.FAILED, "player died");
            return;
        }
        job.screenOpen = GameVersionBridge.currentScreen(minecraft) != null;
        if (job.screenOpen && job.phase != BuildJob.Phase.WALK) {
            sneakKey.release(minecraft.options.keyShift);
            return;
        }
        job.phaseTicks++;
        switch (job.phase) {
            case SELECT -> selector.select(player, level, job);
            case WALK -> walk(job);
            case AIM -> aim(minecraft, gameMode, player, job);
            case CLICK -> click(minecraft, gameMode, player, job);
            case VERIFY -> verify(level, job);
            case BREAK -> breakBlock(gameMode, player, level, job);
        }
    }

    /** Stops walking and releases keys; the caller decides the job's new state. */
    void halt(Minecraft minecraft, BuildJob job) {
        String gotoId = job.gotoId;
        if (job.phase == BuildJob.Phase.WALK && gotoId != null) {
            walker.cancel(gotoId);
        }
        sneakKey.release(minecraft.options.keyShift);
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (job.phase == BuildJob.Phase.BREAK && gameMode != null) {
            gameMode.stopDestroyBlock();
        }
        job.gotoId = null;
        job.enterPhase(BuildJob.Phase.SELECT);
    }

    private void stop(Minecraft minecraft, BuildJob job, BuildJob.State state, String reason) {
        halt(minecraft, job);
        job.finish(state, reason);
    }

    private void walk(BuildJob job) {
        String gotoId = job.gotoId;
        if (gotoId == null) {
            job.enterPhase(BuildJob.Phase.SELECT);
            return;
        }
        BuildWalker.WalkStatus status = walker.status(gotoId);
        if (status.state().equals("running")) {
            if (job.phaseTicks > MAX_WALK_TICKS) {
                walker.cancel(gotoId);
                job.lastWalkProblem = "walk took longer than " + MAX_WALK_TICKS / 20 + " s";
                job.gotoId = null;
                job.enterPhase(BuildJob.Phase.SELECT);
            }
            return;
        }
        if (!status.state().equals("arrived")) {
            job.lastWalkProblem = status.state() + ": " + status.reason();
        }
        job.gotoId = null;
        job.focus = job.walkTarget;
        job.enterPhase(BuildJob.Phase.SELECT);
    }

    private void aim(Minecraft minecraft, MultiPlayerGameMode gameMode, LocalPlayer player, BuildJob job) {
        BuildTarget target = job.current;
        PlacementSimulator.Click click = job.click;
        if (target == null || click == null) {
            job.enterPhase(BuildJob.Phase.SELECT);
            return;
        }
        switch (BuildInventory.holdItem(gameMode, player, target)) {
            case READY -> {
                player.setYRot(click.yaw());
                player.setXRot(click.pitch());
                // Candles, pickles and the second slab only stack when not sneaking.
                if (!job.stackClick) {
                    sneakKey.hold(minecraft.options.keyShift);
                }
                job.enterPhase(BuildJob.Phase.CLICK);
            }
            case CHANGED, BLOCKED -> {
                // Wait a tick for the slot change (or for the screen to close).
            }
            case MISSING -> selector.stopForMissingMaterials(player, job, target);
        }
    }

    private void click(Minecraft minecraft, MultiPlayerGameMode gameMode, LocalPlayer player, BuildJob job) {
        BuildTarget target = job.current;
        PlacementSimulator.Click click = job.click;
        if (target == null || click == null
                || !GameVersionBridge.itemId(player.getMainHandItem()).equals(target.itemId)) {
            job.enterPhase(BuildJob.Phase.AIM);
            return;
        }
        player.setYRot(click.yaw());
        player.setXRot(click.pitch());
        // No arm swing, as in BlockInteraction: 26.4 dropped the serverbound swing packet.
        gameMode.useItemOn(player, InteractionHand.MAIN_HAND, click.hitResult());
        sneakKey.release(minecraft.options.keyShift);
        if (job.stackClick) {
            target.stackClicks++;
        } else {
            target.placeAttempts++;
        }
        job.enterPhase(BuildJob.Phase.VERIFY);
    }

    private void verify(ClientLevel level, BuildJob job) {
        BuildTarget target = job.current;
        if (target == null) {
            job.enterPhase(BuildJob.Phase.SELECT);
            return;
        }
        if (job.phaseTicks < VERIFY_MIN_TICKS) {
            return;
        }
        BlockState current = level.getBlockState(target.position);
        BlockStateText currentText = BuildStates.text(current);
        if (BuildStateRules.isComplete(currentText, target.text)) {
            job.markDone(target, true);
            job.focus = null;
        } else if (BuildStateRules.needsAnotherStackClick(currentText, target.text)) {
            if (target.stackClicks >= MAX_STACK_CLICKS) {
                job.markFailed(target, BuildTarget.Status.FAILED, "count stuck at " + currentText.format());
            } else {
                job.focus = target;
            }
        } else if (current.isAir() || current.canBeReplaced()) {
            if (job.phaseTicks < VERIFY_MAX_TICKS) {
                return;
            }
            if (target.placeAttempts >= MAX_PLACE_ATTEMPTS) {
                job.markFailed(target, BuildTarget.Status.FAILED, "no block appeared after " + target.placeAttempts
                        + " clicks (server refused: protected area, adventure mode or out of reach?)");
            } else {
                job.focus = target;
            }
        } else if (!target.repaired) {
            target.repaired = true;
            target.breakRequested = true;
            job.focus = target;
        } else {
            job.markFailed(target, BuildTarget.Status.FAILED, "placed " + currentText.format() + " after a repair");
        }
        job.enterPhase(BuildJob.Phase.SELECT);
    }

    private void breakBlock(MultiPlayerGameMode gameMode, LocalPlayer player, ClientLevel level, BuildJob job) {
        BuildTarget target = job.current;
        if (target == null) {
            job.enterPhase(BuildJob.Phase.SELECT);
            return;
        }
        BlockPos position = target.position;
        BlockState current = level.getBlockState(position);
        if (current.isAir() || (!target.text.isAir() && current.canBeReplaced())) {
            target.breakRequested = false;
            job.focus = target;
            job.enterPhase(BuildJob.Phase.SELECT);
            return;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 center = Vec3.atCenterOf(position);
        if (job.phaseTicks > MAX_BREAK_TICKS || eye.distanceTo(center) > player.blockInteractionRange()) {
            gameMode.stopDestroyBlock();
            if (job.phaseTicks > MAX_BREAK_TICKS) {
                job.markFailed(target, BuildTarget.Status.FAILED,
                        "could not break " + BuildStates.text(current).format() + " in " + MAX_BREAK_TICKS / 20 + " s");
            }
            job.enterPhase(BuildJob.Phase.SELECT);
            return;
        }
        Direction face = Direction.getApproximateNearest(eye.subtract(center));
        Vec3 facePoint = center.add(face.getUnitVec3().scale(0.5));
        player.setYRot(PlacementSimulator.yawTowards(eye, facePoint));
        player.setXRot(PlacementSimulator.pitchTowards(eye, facePoint));
        if (job.phaseTicks == 1) {
            gameMode.startDestroyBlock(position, face);
        } else {
            gameMode.continueDestroyBlock(position, face);
        }
    }
}
