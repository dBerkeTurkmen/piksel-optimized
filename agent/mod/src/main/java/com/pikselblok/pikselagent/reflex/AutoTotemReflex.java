package com.pikselblok.pikselagent.reflex;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.ContainerClickType;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/** Keeps a Totem of Undying in the offhand: after one pops, the next one in the inventory is swapped in. */
final class AutoTotemReflex {
    private static final String TOTEM_ID = "minecraft:totem_of_undying";
    private static final int RETRY_TICKS = 4;
    private static final int MAX_CONSECUTIVE_ATTEMPTS = 3;
    private static final int GIVE_UP_TICKS = 200;

    private final ReflexLog log;
    private boolean enabled;
    private int cooldownTicks;
    private int consecutiveAttempts;
    private int totemsSwapped;

    AutoTotemReflex(ReflexLog log) {
        this.log = log;
    }

    void configure(boolean enable) {
        enabled = enable;
        consecutiveAttempts = 0;
    }

    JsonObject settings() {
        JsonObject json = new JsonObject();
        json.addProperty("enabled", enabled);
        json.addProperty("totemsSwapped", totemsSwapped);
        return json;
    }

    void onEndTick(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (!enabled || player == null || gameMode == null || player.isDeadOrDying()) {
            return;
        }
        if (isTotem(player.getOffhandItem())) {
            consecutiveAttempts = 0;
            return;
        }
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }
        if (GameVersionBridge.currentScreen(minecraft) != null || !(player.containerMenu instanceof InventoryMenu)) {
            return;
        }
        int totemIndex = findTotem(player.getInventory());
        if (totemIndex < 0) {
            return;
        }
        if (consecutiveAttempts >= MAX_CONSECUTIVE_ATTEMPTS) {
            log.add("totem swap from " + totemIndex + " has no effect; pausing auto-totem for 10 s");
            consecutiveAttempts = 0;
            cooldownTicks = GIVE_UP_TICKS;
            return;
        }
        consecutiveAttempts++;
        cooldownTicks = RETRY_TICKS;
        GameVersionBridge.clickContainerSlot(gameMode, player.inventoryMenu.containerId,
                PlayerMenuSlots.ofInventoryIndex(totemIndex), PlayerMenuSlots.OFFHAND_SWAP_BUTTON,
                ContainerClickType.SWAP, player);
        totemsSwapped++;
        log.add("moved a totem from inventory slot " + totemIndex + " to the offhand");
    }

    private static int findTotem(Inventory inventory) {
        for (int index = 0; index < PlayerMenuSlots.MAIN_INVENTORY_END; index++) {
            if (isTotem(inventory.getItem(index))) {
                return index;
            }
        }
        return -1;
    }

    private static boolean isTotem(ItemStack stack) {
        return !stack.isEmpty() && GameVersionBridge.itemId(stack).equals(TOTEM_ID);
    }
}
