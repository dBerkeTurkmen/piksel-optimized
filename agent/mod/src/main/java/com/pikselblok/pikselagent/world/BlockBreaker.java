package com.pikselblok.pikselagent.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Breaks blocks from where the player stands, one per job step, driven by the client tick like holding the attack key.
 * Unlike Baritone it never digs a path or places blocks, which protected server mines refuse ("Bu bölgede bunu
 * yapamazsın"). A block counts as broken only if it is still gone a few ticks later, because a server that denies the
 * break puts it back. Client thread only.
 */
final class BlockBreaker {
    private static final int CONFIRM_TICKS = 6;
    private static final int MAX_TICKS_PER_BLOCK = 200;
    private static final int MAX_DENIALS_IN_A_ROW = 3;

    /** Picks the next block and the face to hit, skipping the given positions; null when nothing is left in reach. */
    @FunctionalInterface
    interface TargetPicker {
        @Nullable Target pick(LocalPlayer player, Set<BlockPos> skipped);
    }

    record Target(BlockPos position, Direction face) {}

    private static final class Job {
        final TargetPicker picker;
        final int wanted;
        final long deadlineMillis;
        final CompletableFuture<JsonObject> result = new CompletableFuture<>();
        final Set<BlockPos> skipped = new HashSet<>();
        final JsonArray broken = new JsonArray();
        int denied;
        int deniedInARow;
        int tooSlow;
        @Nullable Target current;
        String currentBlockId = "";
        int ticksOnTarget;
        int confirmTicks = -1;

        Job(TargetPicker picker, int wanted, long deadlineMillis) {
            this.picker = picker;
            this.wanted = wanted;
            this.deadlineMillis = deadlineMillis;
        }
    }

    private @Nullable Job job;

    CompletableFuture<JsonObject> start(TargetPicker picker, int wanted, long timeoutMillis) {
        if (job != null) {
            throw new IllegalStateException("another break job is running");
        }
        Job started = new Job(picker, wanted, System.currentTimeMillis() + timeoutMillis);
        job = started;
        return started.result;
    }

    void cancel(Minecraft minecraft, String reason) {
        if (job != null) {
            finish(minecraft, job, reason);
        }
    }

    void onEndTick(Minecraft minecraft) {
        Job current = job;
        if (current == null) {
            return;
        }
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (player == null || level == null || gameMode == null) {
            finish(minecraft, current, "left the world");
            return;
        }
        if (GameVersionBridge.currentScreen(minecraft) != null) {
            finish(minecraft, current, "a screen opened");
            return;
        }
        if (System.currentTimeMillis() > current.deadlineMillis) {
            finish(minecraft, current, "timed out");
            return;
        }
        step(minecraft, current, player, level, gameMode);
    }

    private void step(Minecraft minecraft, Job current, LocalPlayer player, ClientLevel level, MultiPlayerGameMode gameMode) {
        Target target = current.current;
        if (target == null) {
            if (current.broken.size() >= current.wanted) {
                finish(minecraft, current, "done");
                return;
            }
            target = current.picker.pick(player, current.skipped);
            if (target == null) {
                finish(minecraft, current, current.broken.isEmpty() && current.skipped.isEmpty()
                        ? "nothing matching in reach and in sight; walk closer"
                        : "no more matching blocks in reach");
                return;
            }
            current.current = target;
            current.currentBlockId = BuiltInRegistries.BLOCK.getKey(level.getBlockState(target.position()).getBlock()).toString();
            current.ticksOnTarget = 0;
            current.confirmTicks = -1;
            selectFastestTool(player.getInventory(), level.getBlockState(target.position()));
        }
        BlockPos position = target.position();
        boolean gone = level.getBlockState(position).isAir();
        if (current.confirmTicks >= 0) {
            if (!gone) {
                current.denied++;
                current.deniedInARow++;
                nextTarget(current, true);
                if (current.deniedInARow >= MAX_DENIALS_IN_A_ROW) {
                    finish(minecraft, current, "the server put the last " + MAX_DENIALS_IN_A_ROW
                            + " blocks back (protected region?)");
                }
            } else if (++current.confirmTicks >= CONFIRM_TICKS) {
                JsonObject brokenBlock = new JsonObject();
                brokenBlock.addProperty("block", current.currentBlockId);
                brokenBlock.addProperty("x", position.getX());
                brokenBlock.addProperty("y", position.getY());
                brokenBlock.addProperty("z", position.getZ());
                current.broken.add(brokenBlock);
                current.deniedInARow = 0;
                nextTarget(current, false);
            }
            return;
        }
        if (gone) {
            gameMode.stopDestroyBlock();
            current.confirmTicks = 0;
            return;
        }
        if (++current.ticksOnTarget > MAX_TICKS_PER_BLOCK) {
            gameMode.stopDestroyBlock();
            current.tooSlow++;
            nextTarget(current, true);
            return;
        }
        lookAt(player, faceCenter(position, target.face()));
        if (current.ticksOnTarget == 1) {
            gameMode.startDestroyBlock(position, target.face());
        } else {
            gameMode.continueDestroyBlock(position, target.face());
        }
    }

    private static void nextTarget(Job current, boolean skip) {
        Target target = current.current;
        if (skip && target != null) {
            current.skipped.add(target.position());
        }
        current.current = null;
    }

    private void finish(Minecraft minecraft, Job finished, String stopReason) {
        job = null;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (gameMode != null) {
            gameMode.stopDestroyBlock();
        }
        JsonObject result = new JsonObject();
        result.addProperty("brokenCount", finished.broken.size());
        result.addProperty("requested", finished.wanted);
        result.addProperty("deniedByServer", finished.denied);
        result.addProperty("tooSlowToBreak", finished.tooSlow);
        result.addProperty("stopReason", stopReason);
        result.add("broken", finished.broken);
        finished.result.complete(result);
    }

    /** The visible face nearest to the eye, or null when every face is hidden behind other blocks or out of reach. */
    static @Nullable Direction visibleFace(ClientLevel level, LocalPlayer player, BlockPos position) {
        if (!player.isWithinBlockInteractionRange(position, 0)) {
            return null;
        }
        Vec3 eye = player.getEyePosition();
        Direction best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Direction face : Direction.values()) {
            Vec3 point = faceCenter(position, face);
            double distance = eye.distanceToSqr(point);
            if (distance >= bestDistance) {
                continue;
            }
            BlockHitResult hit = level.clip(new ClipContext(eye, point.add(Vec3.atCenterOf(position).subtract(point).scale(0.02)),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(position)) {
                best = hit.getDirection();
                bestDistance = distance;
            }
        }
        return best;
    }

    private static Vec3 faceCenter(BlockPos position, Direction face) {
        return Vec3.atCenterOf(position).add(face.getUnitVec3().scale(0.5));
    }

    private static void selectFastestTool(Inventory inventory, BlockState state) {
        int bestSlot = inventory.getSelectedSlot();
        float bestSpeed = inventory.getItem(bestSlot).getDestroySpeed(state);
        for (int slot = 0; slot < 9; slot++) {
            float speed = inventory.getItem(slot).getDestroySpeed(state);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                bestSlot = slot;
            }
        }
        inventory.setSelectedSlot(bestSlot);
    }

    private static void lookAt(LocalPlayer player, Vec3 point) {
        Vec3 delta = point.subtract(player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        player.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        player.setXRot((float) Math.toDegrees(-Math.atan2(delta.y, horizontal)));
    }
}
