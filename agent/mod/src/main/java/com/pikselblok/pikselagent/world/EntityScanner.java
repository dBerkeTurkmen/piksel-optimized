package com.pikselblok.pikselagent.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/** Lists entities around the player from the client level. Client thread only. */
final class EntityScanner {
    private EntityScanner() {}

    static JsonObject scan(Minecraft minecraft, double radius, EntityFilter filter, int limit) {
        ClientLevel level = WorldAccess.requireLevel(minecraft);
        LocalPlayer player = WorldAccess.requirePlayer(minecraft);
        AABB area = player.getBoundingBox().inflate(radius);
        double radiusSquared = radius * radius;
        List<Entity> candidates = level.getEntities(
                player,
                area,
                entity -> player.distanceToSqr(entity) <= radiusSquared && filter.matches(EntityJson.factsOf(entity)));
        List<Entity> nearestFirst = candidates.stream()
                .sorted(Comparator.comparingDouble(player::distanceToSqr))
                .toList();
        JsonArray entities = new JsonArray();
        for (Entity entity : nearestFirst.stream().limit(limit).toList()) {
            entities.add(EntityJson.of(entity, player));
        }
        JsonObject json = new JsonObject();
        json.addProperty("radius", radius);
        json.addProperty("matched", nearestFirst.size());
        json.addProperty("returned", entities.size());
        json.add("entities", entities);
        return json;
    }
}
