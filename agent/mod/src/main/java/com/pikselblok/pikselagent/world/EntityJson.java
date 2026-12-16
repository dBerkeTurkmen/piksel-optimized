package com.pikselblok.pikselagent.world;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.inventory.ItemStackJson;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/** Entity to JSON. Client thread only. */
final class EntityJson {
    private EntityJson() {}

    static EntityFilter.EntityFacts factsOf(Entity entity) {
        return new EntityFilter.EntityFacts(
                typeId(entity),
                entity instanceof Player,
                entity instanceof Enemy,
                entity instanceof ItemEntity);
    }

    static String typeId(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    static JsonObject of(Entity entity, Entity origin) {
        JsonObject json = new JsonObject();
        json.addProperty("id", entity.getId());
        json.addProperty("uuid", entity.getUUID().toString());
        json.addProperty("type", typeId(entity));
        json.addProperty("name", entity.getName().getString());
        if (entity.hasCustomName()) {
            json.addProperty("customName", entity.getCustomName().getString());
        }
        json.addProperty("x", entity.getX());
        json.addProperty("y", entity.getY());
        json.addProperty("z", entity.getZ());
        json.addProperty("distance", entity.distanceTo(origin));
        if (entity instanceof LivingEntity living) {
            json.addProperty("health", living.getHealth());
            json.addProperty("maxHealth", living.getMaxHealth());
        }
        if (entity instanceof Player player) {
            json.add("mainHand", ItemStackJson.of(player.getMainHandItem()));
            json.add("offhand", ItemStackJson.of(player.getOffhandItem()));
            JsonObject armor = new JsonObject();
            armor.add("head", ItemStackJson.of(player.getItemBySlot(EquipmentSlot.HEAD)));
            armor.add("chest", ItemStackJson.of(player.getItemBySlot(EquipmentSlot.CHEST)));
            armor.add("legs", ItemStackJson.of(player.getItemBySlot(EquipmentSlot.LEGS)));
            armor.add("feet", ItemStackJson.of(player.getItemBySlot(EquipmentSlot.FEET)));
            json.add("armor", armor);
        }
        if (entity instanceof ItemEntity itemEntity) {
            json.add("item", ItemStackJson.of(itemEntity.getItem()));
        }
        return json;
    }
}
