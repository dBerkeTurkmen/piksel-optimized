package com.pikselblok.pikselagent.reflex;

import com.pikselblok.pikselagent.reflex.ArmorScoring.ArmorStats;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.Equippable;
import org.jspecify.annotations.Nullable;

/** Reads the armor slot and stats of a stack from its components. Client thread only. */
final class ArmorStatsReader {
    private ArmorStatsReader() {}

    static @Nullable EquipmentSlot armorSlotOf(ItemStack stack) {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable == null) {
            return null;
        }
        EquipmentSlot slot = equippable.slot();
        return slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET
                ? slot
                : null;
    }

    static ArmorStats statsOf(ItemStack stack) {
        double defense = 0;
        double toughness = 0;
        double knockbackResistance = 0;
        ItemAttributeModifiers modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (modifiers != null) {
            for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
                if (entry.modifier().operation() != AttributeModifier.Operation.ADD_VALUE) {
                    continue;
                }
                double amount = entry.modifier().amount();
                if (entry.attribute().value() == Attributes.ARMOR.value()) {
                    defense += amount;
                } else if (entry.attribute().value() == Attributes.ARMOR_TOUGHNESS.value()) {
                    toughness += amount;
                } else if (entry.attribute().value() == Attributes.KNOCKBACK_RESISTANCE.value()) {
                    knockbackResistance += amount;
                }
            }
        }
        double durability = stack.getMaxDamage() <= 0
                ? 1.0
                : 1.0 - (double) stack.getDamageValue() / stack.getMaxDamage();
        return new ArmorStats(defense, toughness, knockbackResistance, durability, stack.isEnchanted());
    }
}
