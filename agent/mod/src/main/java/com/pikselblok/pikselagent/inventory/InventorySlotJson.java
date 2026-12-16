package com.pikselblok.pikselagent.inventory;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/** Menu slots to JSON with semantic names. Client thread only. */
final class InventorySlotJson {
    private static final int CRAFTING_RESULT_MENU_SLOT = 0;

    private InventorySlotJson() {}

    static JsonObject of(AbstractContainerMenu menu, int menuSlot, Player player) {
        Slot slot = menu.slots.get(menuSlot);
        JsonObject json = new JsonObject();
        json.addProperty("menuSlot", menuSlot);
        if (slot.container instanceof Inventory) {
            json.addProperty("name", PlayerSlotNames.ofInventoryIndex(slot.getContainerSlot()));
            json.addProperty("group", PlayerSlotNames.groupOfInventoryIndex(slot.getContainerSlot()));
        } else if (menu == player.inventoryMenu) {
            boolean isResult = menuSlot == CRAFTING_RESULT_MENU_SLOT;
            json.addProperty("name", isResult ? "crafting.result" : "crafting.grid." + slot.getContainerSlot());
            json.addProperty("group", "crafting");
        } else {
            json.addProperty("name", "container." + slot.getContainerSlot());
            json.addProperty("group", "container");
        }
        json.add("item", ItemStackJson.of(slot.getItem()));
        return json;
    }

    static JsonArray ofSlots(AbstractContainerMenu menu, Player player, boolean includeEmpty, boolean playerPart) {
        JsonArray slots = new JsonArray();
        for (int menuSlot = 0; menuSlot < menu.slots.size(); menuSlot++) {
            Slot slot = menu.slots.get(menuSlot);
            boolean isPlayerSlot = slot.container instanceof Inventory;
            if (isPlayerSlot != playerPart || (!includeEmpty && !slot.hasItem())) {
                continue;
            }
            slots.add(of(menu, menuSlot, player));
        }
        return slots;
    }
}
