package com.pikselblok.pikselagent.inventory;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jspecify.annotations.Nullable;

/** Item stack to JSON for every route that shows items. Client thread only. */
public final class ItemStackJson {
    private ItemStackJson() {}

    /** An empty stack becomes {@code {"empty": true}} so agents never mistake air for an item. */
    public static JsonObject of(ItemStack stack) {
        JsonObject json = new JsonObject();
        if (stack.isEmpty()) {
            json.addProperty("empty", true);
            return json;
        }
        json.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        json.addProperty("count", stack.getCount());
        json.addProperty("name", stack.getHoverName().getString());
        json.addProperty("hasCustomName", stack.has(DataComponents.CUSTOM_NAME));
        if (stack.isDamageableItem()) {
            JsonObject durability = new JsonObject();
            durability.addProperty("damage", stack.getDamageValue());
            durability.addProperty("max", stack.getMaxDamage());
            durability.addProperty("remaining", stack.getMaxDamage() - stack.getDamageValue());
            json.add("durability", durability);
        }
        json.add("enchantments", enchantments(stack.getEnchantments()));
        ItemEnchantments stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
        if (stored != null && !stored.isEmpty()) {
            json.add("storedEnchantments", enchantments(stored));
        }
        json.add("lore", lore(stack.get(DataComponents.LORE)));
        return json;
    }

    private static JsonArray enchantments(ItemEnchantments enchantments) {
        JsonArray array = new JsonArray();
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            JsonObject enchantment = new JsonObject();
            enchantment.addProperty("id", entry.getKey().getRegisteredName());
            enchantment.addProperty("level", entry.getIntValue());
            array.add(enchantment);
        }
        return array;
    }

    private static JsonArray lore(@Nullable ItemLore lore) {
        JsonArray array = new JsonArray();
        if (lore != null) {
            for (Component line : lore.lines()) {
                array.add(line.getString());
            }
        }
        return array;
    }
}
