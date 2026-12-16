package com.pikselblok.pikselagent.reflex;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.ContainerClickType;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Eats when hungry so a planner that thinks in multi-second turns never starves mid-task. Off by default because the
 * same mod runs in the owner's own clients. Client thread only (driven by the end-of-tick event).
 */
final class AutoEatReflex {
    private static final int HOTBAR_SIZE = 9;
    // Eating takes 32 ticks; the margin covers lag before the server confirms the consumed item.
    private static final int EATING_TIMEOUT_TICKS = 60;
    private static final int START_GRACE_TICKS = 10;
    private static final int COOLDOWN_TICKS = 40;
    private static final int LOW_HEALTH = 10;
    // Foods with a harmful side effect (poison, hunger, random teleport) are never picked.
    private static final Set<String> HARMFUL_FOODS = Set.of(
            "minecraft:rotten_flesh", "minecraft:spider_eye", "minecraft:poisonous_potato", "minecraft:pufferfish",
            "minecraft:chorus_fruit", "minecraft:suspicious_stew");

    private boolean enabled;
    private int foodThreshold = 14;
    private int cooldownTicks;
    private @Nullable Meal meal;
    private int eatingTicks;
    private final ReflexLog log;

    private record Meal(
            int previousHotbarSlot,
            int swappedMainSlot,
            int foodBefore,
            String itemId,
            int countBefore) {}

    AutoEatReflex(ReflexLog log) {
        this.log = log;
    }

    void configure(@Nullable Boolean enable, @Nullable Integer threshold) {
        if (enable != null) {
            enabled = enable;
        }
        if (threshold != null) {
            if (threshold < 1 || threshold > 19) {
                throw new IllegalArgumentException("foodThreshold must be 1-19");
            }
            foodThreshold = threshold;
        }
    }

    JsonObject settings() {
        JsonObject json = new JsonObject();
        json.addProperty("enabled", enabled);
        json.addProperty("foodThreshold", foodThreshold);
        json.addProperty("eatingNow", meal != null);
        return json;
    }

    void onEndTick(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (player == null || gameMode == null) {
            if (meal != null) {
                meal = null;
                BaritoneReflexBridge.release();
            }
            return;
        }
        if (meal != null) {
            continueEating(minecraft, player, gameMode, meal);
            return;
        }
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }
        if (!enabled || GameVersionBridge.currentScreen(minecraft) != null || player.isUsingItem() || !player.canEat(false)) {
            return;
        }
        int food = player.getFoodData().getFoodLevel();
        boolean hungry = food <= foodThreshold || (player.getHealth() <= LOW_HEALTH && food < 20);
        if (hungry) {
            startEating(minecraft, player, gameMode, food);
        }
    }

    private void startEating(Minecraft minecraft, LocalPlayer player, MultiPlayerGameMode gameMode, int food) {
        Inventory inventory = player.getInventory();
        int foodSlot = bestFoodSlot(inventory);
        if (foodSlot < 0) {
            cooldownTicks = COOLDOWN_TICKS * 5;
            return;
        }
        int previousHotbarSlot = inventory.getSelectedSlot();
        int swappedMainSlot = -1;
        if (foodSlot < HOTBAR_SIZE) {
            inventory.setSelectedSlot(foodSlot);
        } else if (player.containerMenu instanceof InventoryMenu) {
            // Main inventory slots 9..35 have the same index in the player menu; SWAP is the number-key move.
            GameVersionBridge.clickContainerSlot(gameMode, player.inventoryMenu.containerId, foodSlot,
                    previousHotbarSlot, ContainerClickType.SWAP, player);
            swappedMainSlot = foodSlot;
        } else {
            return;
        }
        BaritoneReflexBridge.acquire();
        ItemStack held = inventory.getItem(inventory.getSelectedSlot());
        meal = new Meal(previousHotbarSlot, swappedMainSlot, food, GameVersionBridge.itemId(held), held.getCount());
        eatingTicks = 0;
        minecraft.options.keyUse.setDown(true);
    }

    private void continueEating(Minecraft minecraft, LocalPlayer player, MultiPlayerGameMode gameMode, Meal current) {
        eatingTicks++;
        // Success is the item being consumed, not the food level: hunger effects can drain food faster than it rises.
        ItemStack held = player.getInventory().getItem(player.getInventory().getSelectedSlot());
        boolean sameItem = GameVersionBridge.itemId(held).equals(current.itemId());
        boolean ate = !sameItem || held.getCount() < current.countBefore();
        boolean interrupted = GameVersionBridge.currentScreen(minecraft) != null;
        boolean neverStarted = eatingTicks > START_GRACE_TICKS && !player.isUsingItem();
        if (!ate && !interrupted && !neverStarted && eatingTicks < EATING_TIMEOUT_TICKS) {
            minecraft.options.keyUse.setDown(true);
            return;
        }
        minecraft.options.keyUse.setDown(false);
        Inventory inventory = player.getInventory();
        if (current.swappedMainSlot() >= 0 && player.containerMenu instanceof InventoryMenu) {
            GameVersionBridge.clickContainerSlot(gameMode, player.inventoryMenu.containerId, current.swappedMainSlot(),
                    current.previousHotbarSlot(), ContainerClickType.SWAP, player);
        } else {
            inventory.setSelectedSlot(current.previousHotbarSlot());
        }
        BaritoneReflexBridge.release();
        int food = player.getFoodData().getFoodLevel();
        String failure = interrupted ? "a screen opened" : neverStarted ? "the server did not start eating" : "timed out";
        log.add(ate
                ? "ate " + current.itemId() + ": food " + current.foodBefore() + " -> " + food
                : "eating " + current.itemId() + " failed (" + failure + ")");
        meal = null;
        cooldownTicks = COOLDOWN_TICKS;
    }

    private static int bestFoodSlot(Inventory inventory) {
        int bestSlot = -1;
        int bestNutrition = 0;
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inventory.getItem(slot);
            FoodProperties food = stack.get(DataComponents.FOOD);
            if (food == null || HARMFUL_FOODS.contains(GameVersionBridge.itemId(stack))) {
                continue;
            }
            // Prefer the hotbar on ties so nothing has to be swapped.
            if (food.nutrition() > bestNutrition) {
                bestNutrition = food.nutrition();
                bestSlot = slot;
            }
        }
        return bestSlot;
    }
}
