package com.pikselblok.pikselagent.reflex;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Hits hostile mobs in reach with the best hotbar weapon, because a planner turn is slower than a zombie. Named
 * entities (server NPCs) and neutral mobs (endermen, zombified piglins) are only fought after the player was hurt, so
 * the reflex neither clicks hub NPCs nor starts fights. Off by default. Client thread only.
 */
final class AutoDefendReflex {
    private static final float FULL_ATTACK_STRENGTH = 0.95f;
    private static final int CALM_TICKS_BEFORE_ENDING = 30;
    private static final int RECENTLY_HURT_TICKS = 100;
    private static final List<String> WEAPONS_BEST_FIRST = List.of(
            "netherite_sword", "diamond_sword", "iron_sword", "copper_sword", "stone_sword", "golden_sword",
            "wooden_sword", "netherite_axe", "diamond_axe", "iron_axe", "copper_axe", "stone_axe", "golden_axe",
            "wooden_axe");

    private final ReflexLog log;
    private boolean enabled;
    private int recentlyHurtTicks;
    private @Nullable Fight fight;

    private static final class Fight {
        final int previousHotbarSlot;
        int hits;
        int calmTicks;
        String lastTarget = "";

        Fight(int previousHotbarSlot) {
            this.previousHotbarSlot = previousHotbarSlot;
        }
    }

    AutoDefendReflex(ReflexLog log) {
        this.log = log;
    }

    void configure(boolean enable) {
        enabled = enable;
    }

    JsonObject settings() {
        JsonObject json = new JsonObject();
        json.addProperty("enabled", enabled);
        json.addProperty("fightingNow", fight != null);
        return json;
    }

    void onEndTick(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        ClientLevel level = minecraft.level;
        if (player == null || gameMode == null || level == null || !player.isAlive()) {
            if (fight != null) {
                endFight(player);
            }
            return;
        }
        recentlyHurtTicks = player.hurtTime > 0 ? RECENTLY_HURT_TICKS : Math.max(0, recentlyHurtTicks - 1);
        if (!enabled) {
            if (fight != null) {
                endFight(player);
            }
            return;
        }
        if (GameVersionBridge.currentScreen(minecraft) != null) {
            return;
        }
        LivingEntity threat = nearestThreat(level, player);
        if (threat == null) {
            if (fight != null && ++fight.calmTicks >= CALM_TICKS_BEFORE_ENDING) {
                endFight(player);
            }
            return;
        }
        Fight current = fight;
        if (current == null) {
            current = new Fight(player.getInventory().getSelectedSlot());
            fight = current;
            selectBestWeapon(player.getInventory());
            BaritoneReflexBridge.acquire();
        }
        current.calmTicks = 0;
        lookAt(player, threat.getBoundingBox().getCenter());
        if (player.getAttackStrengthScale(0.5f) >= FULL_ATTACK_STRENGTH) {
            gameMode.attack(player, threat);
            current.hits++;
            current.lastTarget = BuiltInRegistries.ENTITY_TYPE.getKey(threat.getType()).getPath();
        }
    }

    private @Nullable LivingEntity nearestThreat(ClientLevel level, LocalPlayer player) {
        boolean recentlyHurt = recentlyHurtTicks > 0;
        double range = player.entityInteractionRange();
        return level.getEntities(player, player.getBoundingBox().inflate(range + 1), entity -> isThreat(entity, player, recentlyHurt))
                .stream()
                .map(LivingEntity.class::cast)
                .min(Comparator.comparingDouble(player::distanceToSqr))
                .orElse(null);
    }

    private static boolean isThreat(Entity entity, LocalPlayer player, boolean recentlyHurt) {
        if (!(entity instanceof LivingEntity living) || !(entity instanceof Enemy) || !living.isAlive()) {
            return false;
        }
        if (!player.isWithinEntityInteractionRange(entity, 0) || !player.hasLineOfSight(entity)) {
            return false;
        }
        return recentlyHurt || (!(entity instanceof NeutralMob) && !entity.hasCustomName());
    }

    private static void selectBestWeapon(Inventory inventory) {
        int bestSlot = -1;
        int bestRank = Integer.MAX_VALUE;
        for (int slot = 0; slot < 9; slot++) {
            String path = GameVersionBridge.itemId(inventory.getItem(slot)).replace("minecraft:", "");
            int rank = WEAPONS_BEST_FIRST.indexOf(path);
            if (rank >= 0 && rank < bestRank) {
                bestRank = rank;
                bestSlot = slot;
            }
        }
        if (bestSlot >= 0) {
            inventory.setSelectedSlot(bestSlot);
        }
    }

    private void endFight(@Nullable LocalPlayer player) {
        Fight ended = fight;
        fight = null;
        if (ended == null) {
            return;
        }
        BaritoneReflexBridge.release();
        if (player != null) {
            player.getInventory().setSelectedSlot(ended.previousHotbarSlot);
            log.add(String.format(Locale.ROOT, "fought %s (%d hits); health now %.0f/20",
                    ended.lastTarget.isEmpty() ? "a mob" : ended.lastTarget, ended.hits, player.getHealth()));
        }
    }

    private static void lookAt(LocalPlayer player, Vec3 point) {
        Vec3 delta = point.subtract(player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        player.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        player.setXRot((float) Math.toDegrees(-Math.atan2(delta.y, horizontal)));
    }
}
