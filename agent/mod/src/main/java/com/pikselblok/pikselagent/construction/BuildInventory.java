package com.pikselblok.pikselagent.construction;

import com.pikselblok.pikselagent.version.ContainerClickType;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/** Counts items and puts the needed block item into the selected hotbar slot. Client thread only. */
final class BuildInventory {
    private static final int HOTBAR_SIZE = 9;
    private static final int HOTBAR_FIRST_MENU_SLOT = 36;

    enum HeldItem {
        READY,
        /** Moved or created this tick; the click waits one tick so the server sees the slot change first. */
        CHANGED,
        MISSING,
        /** In the main inventory, but a screen blocks moving it. */
        BLOCKED
    }

    private BuildInventory() {}

    static boolean hasInfiniteMaterials(LocalPlayer player) {
        return player.getAbilities().instabuild;
    }

    static Map<String, Integer> counts(LocalPlayer player) {
        Map<String, Integer> counts = new HashMap<>();
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) {
                counts.merge(GameVersionBridge.itemId(stack), stack.getCount(), Integer::sum);
            }
        }
        return counts;
    }

    /**
     * Hotbar first; then a swap from the main inventory into the selected slot, as the number keys do; in creative
     * a fresh stack into an empty (else the selected) hotbar slot, as the creative inventory does.
     */
    static HeldItem holdItem(MultiPlayerGameMode gameMode, LocalPlayer player, BuildTarget target) {
        Inventory inventory = player.getInventory();
        if (GameVersionBridge.itemId(inventory.getItem(inventory.getSelectedSlot())).equals(target.itemId)) {
            return HeldItem.READY;
        }
        for (int slot = 0; slot < HOTBAR_SIZE; slot++) {
            if (GameVersionBridge.itemId(inventory.getItem(slot)).equals(target.itemId)) {
                inventory.setSelectedSlot(slot);
                return HeldItem.CHANGED;
            }
        }
        for (int slot = HOTBAR_SIZE; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (GameVersionBridge.itemId(inventory.getItem(slot)).equals(target.itemId)) {
                if (!(player.containerMenu instanceof InventoryMenu)) {
                    return HeldItem.BLOCKED;
                }
                // Main inventory slots 9..35 have the same index in the player menu.
                GameVersionBridge.clickContainerSlot(gameMode, player.inventoryMenu.containerId, slot,
                        inventory.getSelectedSlot(), ContainerClickType.SWAP, player);
                return HeldItem.CHANGED;
            }
        }
        if (!hasInfiniteMaterials(player)) {
            return HeldItem.MISSING;
        }
        int hotbarSlot = inventory.getSelectedSlot();
        for (int slot = 0; slot < HOTBAR_SIZE; slot++) {
            if (inventory.getItem(slot).isEmpty()) {
                hotbarSlot = slot;
                break;
            }
        }
        ItemStack stack = new ItemStack(target.item);
        stack.setCount(stack.getMaxStackSize());
        inventory.setSelectedSlot(hotbarSlot);
        inventory.setItem(hotbarSlot, stack.copy());
        gameMode.handleCreativeModeItemAdd(stack, HOTBAR_FIRST_MENU_SLOT + hotbarSlot);
        return HeldItem.CHANGED;
    }
}
