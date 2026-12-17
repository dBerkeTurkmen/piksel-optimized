package com.pikselblok.pikselagent.motion;

import java.util.Locale;
import java.util.SplittableRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Glides with an elytra like a player: jump, press jump again in the air to open the wings, then steer only by
 * looking (yaw toward the target, pitch from {@link GlidePitchController}), optionally firing rockets from the hotbar.
 * Terrain comes from the client heightmaps below and ahead, so caves and nether roofs are not seen. Client thread only.
 */
final class ElytraPilot implements MotionJobRunner.Ticker<ElytraJob> {
    private static final int MAX_TAKEOFF_TICKS = 60;
    private static final int TICKS_BETWEEN_BOOSTS = 40;
    private static final double[] TERRAIN_LOOKAHEAD_BLOCKS = {0, 6, 12, 20, 30};

    private final SplittableRandom random = new SplittableRandom();

    static boolean hasUsableElytra(LocalPlayer player) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        return chest.is(Items.ELYTRA) && chest.getDamageValue() < chest.getMaxDamage() - 1;
    }

    @Override
    public void tick(Minecraft minecraft, LocalPlayer player, ElytraJob job, HeldKeys keys) {
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        double dx = job.settings.targetX() - player.getX();
        double dz = job.settings.targetZ() - player.getZ();
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
        job.lastX = player.getX();
        job.lastY = player.getY();
        job.lastZ = player.getZ();
        job.lastHorizontalDistance = horizontalDistance;
        job.lastSpeed = player.getDeltaMovement().length();
        if (!player.isFallFlying() && !hasUsableElytra(player)) {
            job.finish(MotionJob.State.FAILED, "no usable elytra in the chest slot (missing or about to break)");
            return;
        }
        switch (job.phase) {
            case TAKEOFF -> takeOff(minecraft, player, job, keys, dx, dz);
            case GLIDING -> glide(minecraft, player, level, job, keys, dx, dz, horizontalDistance);
        }
    }

    private void takeOff(Minecraft minecraft, LocalPlayer player, ElytraJob job, HeldKeys keys, double dx,
            double dz) {
        if (player.isFallFlying()) {
            keys.releaseAll();
            job.phase = ElytraJob.Phase.GLIDING;
            return;
        }
        if (++job.takeoffTicks > MAX_TAKEOFF_TICKS) {
            job.finish(MotionJob.State.FAILED, "the elytra did not open within 3 s (needs open air above; not in"
                    + " water, on a ladder or under levitation)");
            return;
        }
        turnToward(player, AimMath.rotationTowards(dx, 0, dz).yaw(), -10.0);
        if (player.onGround()) {
            // Jump off the ground; the wings open on a fresh jump press while airborne.
            keys.set(minecraft.options.keyJump, job.takeoffTicks % 4 == 1);
        } else {
            // Every press after a release is a new edge; the game tries to open the wings on each one.
            keys.set(minecraft.options.keyJump, !keys.isHeldByJob(minecraft.options.keyJump));
        }
    }

    private void glide(Minecraft minecraft, LocalPlayer player, ClientLevel level, ElytraJob job, HeldKeys keys,
            double dx, double dz, double horizontalDistance) {
        keys.releaseAll();
        if (!player.isFallFlying()) {
            if (player.onGround() || player.isInWater()) {
                if (horizontalDistance <= job.settings.tolerance()) {
                    job.finish(MotionJob.State.ARRIVED, String.format(Locale.ROOT,
                            "landed %.1f blocks from the target", horizontalDistance));
                } else {
                    job.finish(MotionJob.State.FAILED, String.format(Locale.ROOT, "landed %.1f blocks short of the"
                            + " target (glide ran out of height; start higher or allow useFireworks)",
                            horizontalDistance));
                }
                return;
            }
            // Gliding stopped in mid-air (the server refused or a wall hit): open the wings again.
            job.phase = ElytraJob.Phase.TAKEOFF;
            job.takeoffTicks = 0;
            return;
        }
        double terrainTop = terrainTopBelowAndAhead(level, player);
        double altitude = Double.isNaN(terrainTop) ? job.settings.cruiseClearance() : player.getY() - terrainTop;
        double landingY = landingY(level, job, terrainTop, player.getY());
        int fireworkSlot = job.settings.useFireworks() ? hotbarSlotOf(player, Items.FIREWORK_ROCKET) : -1;
        boolean boostReady = fireworkSlot >= 0 && job.ticks() - job.lastBoostTick >= TICKS_BETWEEN_BOOSTS;
        GlidePitchController.GlideCommand command = job.controller.decide(new GlidePitchController.GlideInput(
                horizontalDistance, altitude, player.getY() - landingY, job.lastSpeed, boostReady));
        job.lastAltitude = altitude;
        job.lastPitchCommand = command.pitch();
        job.glidePhase = command.phase();
        turnToward(player, AimMath.rotationTowards(dx, 0, dz).yaw(), command.pitch());
        if (command.boost() && fireworkSlot >= 0) {
            fireRocket(minecraft, player, fireworkSlot);
            job.lastBoostTick = job.ticks();
            job.fireworksUsed++;
        }
    }

    private void turnToward(LocalPlayer player, double yaw, double pitch) {
        AimRotation aim = AimMath.trackStep(new AimRotation(player.getYRot(), player.getXRot()),
                new AimRotation(yaw, pitch), 0.3, 12, 0, random);
        player.setYRot((float) aim.yaw());
        player.setXRot((float) aim.pitch());
    }

    /** Keeps the rockets selected afterwards, as a player holding them would. */
    private static void fireRocket(Minecraft minecraft, LocalPlayer player, int fireworkSlot) {
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (gameMode == null) {
            return;
        }
        player.getInventory().setSelectedSlot(fireworkSlot);
        // useItem, not a use-key click: the key would plant the rocket on a block under the crosshair.
        gameMode.useItem(player, InteractionHand.MAIN_HAND);
    }

    private static double landingY(ClientLevel level, ElytraJob job, double terrainTop, double playerY) {
        Integer requested = job.settings.landingY();
        if (requested != null) {
            return requested;
        }
        int targetX = Mth.floor(job.settings.targetX());
        int targetZ = Mth.floor(job.settings.targetZ());
        if (level.hasChunk(targetX >> 4, targetZ >> 4)) {
            return level.getHeight(Heightmap.Types.MOTION_BLOCKING, targetX, targetZ);
        }
        // Target not loaded yet: assume it lies as high as the terrain here (or well below us if unknown).
        return Double.isNaN(terrainTop) ? playerY - job.settings.cruiseClearance() : terrainTop;
    }

    /** Highest loaded terrain top below the player and along the flight direction; NaN when none is loaded. */
    private static double terrainTopBelowAndAhead(ClientLevel level, LocalPlayer player) {
        Vec3 movement = player.getDeltaMovement();
        double horizontalSpeed = movement.horizontalDistance();
        double directionX = horizontalSpeed > 0.05 ? movement.x / horizontalSpeed : 0;
        double directionZ = horizontalSpeed > 0.05 ? movement.z / horizontalSpeed : 0;
        double highest = Double.NaN;
        for (double ahead : TERRAIN_LOOKAHEAD_BLOCKS) {
            int x = Mth.floor(player.getX() + directionX * ahead);
            int z = Mth.floor(player.getZ() + directionZ * ahead);
            if (!level.hasChunk(x >> 4, z >> 4)) {
                continue;
            }
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Double.isNaN(highest) || top > highest) {
                highest = top;
            }
        }
        return highest;
    }

    static int hotbarSlotOf(LocalPlayer player, Item item) {
        int selected = player.getInventory().getSelectedSlot();
        if (player.getInventory().getItem(selected).is(item)) {
            return selected;
        }
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getItem(slot).is(item)) {
                return slot;
            }
        }
        return -1;
    }
}
