package com.pikselblok.pikselagent.inventory;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/** Builds the JSON of {@code /inventory} and {@code /inventory/container}. Client thread only. */
final class InventoryReader {
    private static final int HOTBAR_FIRST_MENU_SLOT = 36;

    private InventoryReader() {}

    static LocalPlayer requirePlayer(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            throw new IllegalStateException("not in a world");
        }
        return player;
    }

    static JsonObject readPlayerInventory(Minecraft minecraft, boolean includeEmpty) {
        LocalPlayer player = requirePlayer(minecraft);
        AbstractContainerMenu menu = player.inventoryMenu;
        int selected = player.getInventory().getSelectedSlot();
        JsonObject json = new JsonObject();
        json.addProperty("selectedHotbarSlot", selected);
        json.addProperty("selectedMenuSlot", HOTBAR_FIRST_MENU_SLOT + selected);
        json.addProperty("menuId", menu.containerId);
        json.add("slots", InventorySlotJson.ofSlots(menu, player, includeEmpty, true));
        json.add("craftingSlots", InventorySlotJson.ofSlots(menu, player, includeEmpty, false));
        json.add("carried", ItemStackJson.of(menu.getCarried()));
        return json;
    }

    static JsonObject readOpenContainer(Minecraft minecraft, boolean includeEmpty, boolean compact) {
        LocalPlayer player = requirePlayer(minecraft);
        AbstractContainerMenu menu = player.containerMenu;
        JsonObject json = new JsonObject();
        boolean open = menu != player.inventoryMenu;
        json.addProperty("open", open);
        if (!open) {
            return json;
        }
        json.addProperty("menuId", menu.containerId);
        json.addProperty("menuType", menuTypeName(menu));
        Screen screen = GameVersionBridge.currentScreen(minecraft);
        if (screen instanceof AbstractContainerScreen<?>) {
            json.addProperty("title", screen.getTitle().getString());
        }
        json.addProperty("totalSlots", menu.slots.size());
        if (compact) {
            CompactMenuText.Result containerLines =
                    CompactMenuText.of(InventorySlotJson.ofSlots(menu, player, false, false));
            json.add("containerSlots", containerLines.lines());
            json.addProperty("decorationSlotsHidden", containerLines.fillerHidden());
            json.add("playerSlots", CompactMenuText.of(InventorySlotJson.ofSlots(menu, player, false, true)).lines());
        } else {
            json.add("containerSlots", InventorySlotJson.ofSlots(menu, player, includeEmpty, false));
            json.add("playerSlots", InventorySlotJson.ofSlots(menu, player, includeEmpty, true));
        }
        json.add("carried", ItemStackJson.of(menu.getCarried()));
        return json;
    }

    private static String menuTypeName(AbstractContainerMenu menu) {
        try {
            MenuType<?> type = menu.getType();
            return BuiltInRegistries.MENU.getKey(type).toString();
        } catch (UnsupportedOperationException exception) {
            return "unknown";
        }
    }
}
