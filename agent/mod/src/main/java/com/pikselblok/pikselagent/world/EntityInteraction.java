package com.pikselblok.pikselagent.world;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.Comparator;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Attacks or right-clicks an entity the way the attack and use keys do on the entity under the crosshair: the player
 * turns to it first, and it must be within the game's entity reach. Picks the nearest match by id, type or name, so a
 * planner does not have to aim at a moving mob itself.
 */
final class EntityInteraction {
    private static final double SEARCH_RADIUS = 32;
    private static final float FULL_ATTACK_STRENGTH = 0.95f;
    private static final long MAX_COOLDOWN_WAIT_MILLIS = 1500;

    private EntityInteraction() {}

    record EntitySelector(@Nullable Integer entityId, String types, @Nullable String nameContains) {}

    // Runs on the caller's thread: waiting for the attack cooldown must not block the client thread.
    static JsonObject attack(Minecraft minecraft, EntitySelector selector, boolean waitForFullStrength) {
        long deadline = System.currentTimeMillis() + MAX_COOLDOWN_WAIT_MILLIS;
        while (waitForFullStrength
                && System.currentTimeMillis() < deadline
                && ClientThread.call(() -> WorldAccess.requirePlayer(minecraft).getAttackStrengthScale(0.5f))
                        < FULL_ATTACK_STRENGTH) {
            sleepBriefly();
        }
        return ClientThread.call(() -> {
            LocalPlayer player = WorldAccess.requirePlayer(minecraft);
            Entity target = findInReach(minecraft, player, selector);
            lookAt(player, target.getBoundingBox().getCenter());
            requireGameMode(minecraft).attack(player, target);
            JsonObject result = new JsonObject();
            result.add("target", EntityJson.of(target, player));
            if (target instanceof LivingEntity living) {
                result.addProperty("healthAfterHitAsSeenByClient", living.getHealth());
            }
            return result;
        });
    }

    static JsonObject interact(Minecraft minecraft, EntitySelector selector) {
        LocalPlayer player = WorldAccess.requirePlayer(minecraft);
        Entity target = findInReach(minecraft, player, selector);
        Vec3 point = target.getBoundingBox().getCenter();
        lookAt(player, point);
        InteractionResult interaction = GameVersionBridge.interactWithEntity(
                requireGameMode(minecraft), player, target, new EntityHitResult(target, point), InteractionHand.MAIN_HAND);
        JsonObject result = new JsonObject();
        result.add("target", EntityJson.of(target, player));
        result.addProperty("result", interaction.getClass().getSimpleName());
        result.addProperty("consumed", interaction.consumesAction());
        return result;
    }

    private static Entity findInReach(Minecraft minecraft, LocalPlayer player, EntitySelector selector) {
        EntityFilter filter = EntityFilter.parse(selector.types());
        String wantedName = selector.nameContains() == null ? null : selector.nameContains().toLowerCase(Locale.ROOT);
        Entity nearest = WorldAccess.requireLevel(minecraft)
                .getEntities(player, player.getBoundingBox().inflate(SEARCH_RADIUS), entity -> entity.isAlive()
                        && (selector.entityId() == null || entity.getId() == selector.entityId())
                        && filter.matches(EntityJson.factsOf(entity))
                        && (wantedName == null || plainName(entity).contains(wantedName)))
                .stream()
                .min(Comparator.comparingDouble(player::distanceToSqr))
                .orElseThrow(() -> new IllegalStateException("no matching entity within " + SEARCH_RADIUS + " blocks"));
        if (!player.isWithinEntityInteractionRange(nearest, 0)) {
            throw new IllegalStateException("nearest match " + EntityJson.typeId(nearest) + " \"" + plainName(nearest)
                    + "\" (id " + nearest.getId() + ") is " + String.format(Locale.ROOT, "%.1f", player.distanceTo(nearest))
                    + " blocks away at " + nearest.blockPosition().toShortString() + ", out of reach ("
                    + player.entityInteractionRange() + "); walk closer first");
        }
        return nearest;
    }

    // Names include the custom name servers give NPCs and holograms, colour codes removed.
    private static String plainName(Entity entity) {
        return entity.getDisplayName().getString().replaceAll("§.", "").toLowerCase(Locale.ROOT);
    }

    private static void lookAt(LocalPlayer player, Vec3 point) {
        Vec3 delta = point.subtract(player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        player.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        player.setXRot((float) Math.toDegrees(-Math.atan2(delta.y, horizontal)));
    }

    private static void sleepBriefly() {
        try {
            Thread.sleep(50);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static MultiPlayerGameMode requireGameMode(Minecraft minecraft) {
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (gameMode == null) {
            throw new IllegalStateException("no game mode yet");
        }
        return gameMode;
    }
}
