package com.pikselblok.pikselagent.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** Hotbar item picks for a fight. Client thread only. */
final class WeaponChooser {
    /** The player's own base values, which the item modifiers are added to. */
    private static final double BASE_ATTACK_DAMAGE = 1.0;
    private static final double BASE_ATTACK_SPEED = 4.0;

    private WeaponChooser() {}

    /**
     * Hotbar slot with the most damage per second (damage x attacks per second), so a sword beats a slower axe as it
     * does when waiting out the cooldown between hits. The selected slot wins ties.
     */
    static int bestMeleeSlot(LocalPlayer player) {
        int selected = player.getInventory().getSelectedSlot();
        int bestSlot = selected;
        double bestRate = damagePerSecond(player.getInventory().getItem(selected));
        for (int slot = 0; slot < 9; slot++) {
            double rate = damagePerSecond(player.getInventory().getItem(slot));
            if (rate > bestRate + 1e-6) {
                bestRate = rate;
                bestSlot = slot;
            }
        }
        return bestSlot;
    }

    static double damagePerSecond(ItemStack stack) {
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,
                ItemAttributeModifiers.EMPTY);
        double damage = modifiers.compute(Attributes.ATTACK_DAMAGE, BASE_ATTACK_DAMAGE, EquipmentSlot.MAINHAND);
        double speed = modifiers.compute(Attributes.ATTACK_SPEED, BASE_ATTACK_SPEED, EquipmentSlot.MAINHAND);
        return damage * Math.max(0.1, speed);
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
