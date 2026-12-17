package com.pikselblok.pikselagent.motion;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.JsonSchema;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Picks an entity by id, type filter and/or name substring, the same parameters as /world/attack_entity. Duplicates
 * the small filter of world/EntityFilter on purpose: that one is package-private to another feature.
 */
public record AgentEntitySelector(@Nullable Integer entityId, Set<String> typeIds, boolean wantsPlayers,
        boolean wantsHostile, @Nullable String nameContains) {

    public static JsonSchema addSchema(JsonSchema schema) {
        return schema
                .integer("entityId", "Entity id from /world/entities", false)
                .string("types", "Filter like /world/entities: players, hostile and/or type ids such as zombie", false)
                .string("name", "Case-insensitive substring of the entity's displayed name", false);
    }

    public static AgentEntitySelector fromRequest(ApiRequest request) {
        Integer entityId = request.has("entityId") ? Integer.valueOf(request.requiredInt("entityId")) : null;
        Set<String> typeIds = new HashSet<>();
        boolean wantsPlayers = false;
        boolean wantsHostile = false;
        for (String rawToken : request.optionalString("types", "").split(",")) {
            String token = rawToken.strip().toLowerCase(Locale.ROOT);
            switch (token) {
                case "" -> {}
                case "players" -> wantsPlayers = true;
                case "hostile" -> wantsHostile = true;
                default -> typeIds.add(token.contains(":") ? token : "minecraft:" + token);
            }
        }
        String name = request.has("name") ? request.requiredString("name").toLowerCase(Locale.ROOT) : null;
        if (entityId == null && typeIds.isEmpty() && !wantsPlayers && !wantsHostile && name == null) {
            throw new IllegalArgumentException("pick the entity with entityId, types and/or name");
        }
        return new AgentEntitySelector(entityId, typeIds, wantsPlayers, wantsHostile, name);
    }

    public boolean matches(Entity entity) {
        if (entityId != null && entity.getId() != entityId) {
            return false;
        }
        boolean anyTypeFilter = wantsPlayers || wantsHostile || !typeIds.isEmpty();
        boolean typeMatches = !anyTypeFilter
                || (wantsPlayers && entity instanceof Player)
                || (wantsHostile && entity instanceof Enemy)
                || typeIds.contains(typeId(entity));
        return typeMatches && (nameContains == null || plainName(entity).contains(nameContains));
    }

    /** Nearest living (non-item) match within {@code radius} blocks of the player, excluding the player. */
    public @Nullable Entity findNearest(ClientLevel level, LocalPlayer player, double radius) {
        return level.getEntities(player, player.getBoundingBox().inflate(radius),
                        entity -> entity.isAlive() && !(entity instanceof ItemEntity) && matches(entity))
                .stream()
                .min(Comparator.comparingDouble(player::distanceToSqr))
                .orElse(null);
    }

    public Entity requireNearest(ClientLevel level, LocalPlayer player, double radius) {
        Entity entity = findNearest(level, player, radius);
        if (entity == null) {
            throw new IllegalStateException("no matching entity within " + (int) radius + " blocks");
        }
        return entity;
    }

    public static String typeId(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    // Names include the custom names servers give NPCs, colour codes removed.
    public static String plainName(Entity entity) {
        return entity.getDisplayName().getString().replaceAll("§.", "").toLowerCase(Locale.ROOT);
    }

    public static JsonObject describe(Entity entity, Entity origin) {
        JsonObject json = new JsonObject();
        json.addProperty("id", entity.getId());
        json.addProperty("type", typeId(entity));
        json.addProperty("name", entity.getDisplayName().getString());
        json.addProperty("x", MotionJob.roundToHundredths(entity.getX()));
        json.addProperty("y", MotionJob.roundToHundredths(entity.getY()));
        json.addProperty("z", MotionJob.roundToHundredths(entity.getZ()));
        json.addProperty("distance", MotionJob.roundToHundredths(origin.distanceTo(entity)));
        if (entity instanceof LivingEntity living) {
            json.addProperty("health", living.getHealth());
            json.addProperty("maxHealth", living.getMaxHealth());
        }
        return json;
    }
}
