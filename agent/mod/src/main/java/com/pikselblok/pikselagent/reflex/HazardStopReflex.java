package com.pikselblok.pikselagent.reflex;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.reflex.HazardPlanner.Hazard;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Releases the forward key while the next step would enter lava, fire or a damaging block, drop further
 * than maxFallBlocks, or fall into the void. Runs at the start of a tick, before the player's movement reads the
 * keys, so it also overrides /goto and held keys. Client thread only.
 */
final class HazardStopReflex {
    static final int DEFAULT_MAX_FALL_BLOCKS = 3;
    private static final int MAXIMUM_MAX_FALL_BLOCKS = 100;

    private final ReflexLog log;
    private boolean enabled;
    private int maxFallBlocks = DEFAULT_MAX_FALL_BLOCKS;
    private boolean blocking;
    private int stopCount;

    HazardStopReflex(ReflexLog log) {
        this.log = log;
    }

    void configure(@Nullable Boolean enable, @Nullable Integer fallBlocks) {
        if (enable != null) {
            enabled = enable;
        }
        if (fallBlocks != null) {
            if (fallBlocks < 1 || fallBlocks > MAXIMUM_MAX_FALL_BLOCKS) {
                throw new IllegalArgumentException("hazardMaxFall must be 1-" + MAXIMUM_MAX_FALL_BLOCKS);
            }
            maxFallBlocks = fallBlocks;
        }
    }

    JsonObject settings() {
        JsonObject json = new JsonObject();
        json.addProperty("enabled", enabled);
        json.addProperty("maxFallBlocks", maxFallBlocks);
        json.addProperty("stopping", blocking);
        json.addProperty("stopsSoFar", stopCount);
        return json;
    }

    void onStartTick(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        Options options = minecraft.options;
        boolean movingForward = options.keyUp.isDown();
        if (!enabled || player == null || level == null || !movingForward || !canWalkIntoHazards(player)) {
            blocking = false;
            return;
        }
        boolean checkFalls = player.onGround() && !options.keyJump.isDown() && !player.isShiftKeyDown();
        Hazard hazard = HazardPlanner.nextStepHazard(
                new LevelHazardWorld(level),
                level.getMinY(),
                player.getX(),
                player.getY(),
                player.getZ(),
                player.getYRot(),
                maxFallBlocks,
                checkFalls);
        if (hazard == null) {
            blocking = false;
            return;
        }
        release(options.keyUp);
        if (!blocking) {
            blocking = true;
            stopCount++;
            log.add("stopped walking: " + hazard.describe() + " ahead of " + player.blockPosition().toShortString());
        }
    }

    private static boolean canWalkIntoHazards(LocalPlayer player) {
        // Already in lava the way out is forward; flying and spectators cannot fall or burn by walking.
        return !player.isInLava() && !player.getAbilities().flying && !player.isSpectator() && !player.isDeadOrDying();
    }

    private static void release(KeyMapping mapping) {
        if (mapping.isDown()) {
            mapping.setDown(false);
        }
    }
}
