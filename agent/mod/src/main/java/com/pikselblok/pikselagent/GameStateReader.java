package com.pikselblok.pikselagent;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.camera.ConnectionController;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Builds JSON snapshots of client state. Must run on the client thread. */
final class GameStateReader {
    private GameStateReader() {}

    static JsonObject readState(Minecraft minecraft) {
        JsonObject state = new JsonObject();
        ServerData server = minecraft.getCurrentServer();
        state.addProperty("server", server == null ? null : server.ip);
        state.addProperty("connected", ConnectionController.isConnected(minecraft));
        LocalPlayer player = minecraft.player;
        if (player != null) {
            JsonObject playerJson = new JsonObject();
            playerJson.addProperty("name", player.getName().getString());
            playerJson.addProperty("x", player.getX());
            playerJson.addProperty("y", player.getY());
            playerJson.addProperty("z", player.getZ());
            playerJson.addProperty("yaw", player.getYRot());
            playerJson.addProperty("pitch", player.getXRot());
            playerJson.addProperty("health", player.getHealth());
            playerJson.addProperty("food", player.getFoodData().getFoodLevel());
            playerJson.addProperty("dimension", player.level().dimension().identifier().toString());
            playerJson.addProperty("selectedHotbarSlot", player.getInventory().getSelectedSlot());
            playerJson.add("inventory", readSlots(minecraft, player.inventoryMenu));
            state.add("player", playerJson);
        }
        state.add("screen", readScreen(minecraft));
        return state;
    }

    private static JsonObject readScreen(Minecraft minecraft) {
        Screen screen = GameVersionBridge.currentScreen(minecraft);
        JsonObject screenJson = new JsonObject();
        if (screen == null) {
            screenJson.addProperty("open", false);
            return screenJson;
        }
        screenJson.addProperty("open", true);
        screenJson.addProperty("class", screen.getClass().getName());
        screenJson.addProperty("title", screen.getTitle().getString());
        screenJson.add("widgets", ScreenWidgets.readWidgets(screen));
        if (screen instanceof AbstractContainerScreen<?> containerScreen) {
            AbstractContainerMenu menu = containerScreen.getMenu();
            screenJson.addProperty("containerId", menu.containerId);
            screenJson.addProperty("slotCount", menu.slots.size());
            screenJson.add("slots", readSlots(minecraft, menu));
            screenJson.add("carried", readStack(minecraft, menu.getCarried()));
        }
        return screenJson;
    }

    private static JsonArray readSlots(Minecraft minecraft, AbstractContainerMenu menu) {
        JsonArray slots = new JsonArray();
        for (Slot slot : menu.slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) {
                continue;
            }
            JsonObject slotJson = readStack(minecraft, stack);
            slotJson.addProperty("slot", slot.index);
            slots.add(slotJson);
        }
        return slots;
    }

    private static JsonObject readStack(Minecraft minecraft, ItemStack stack) {
        JsonObject stackJson = new JsonObject();
        if (stack.isEmpty()) {
            return stackJson;
        }
        stackJson.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        stackJson.addProperty("count", stack.getCount());
        stackJson.addProperty("name", stack.getHoverName().getString());
        Item.TooltipContext tooltipContext =
                minecraft.level == null ? Item.TooltipContext.EMPTY : Item.TooltipContext.of(minecraft.level);
        JsonArray lore = new JsonArray();
        // First tooltip line repeats the name; the rest is lore, enchantments and attributes as the player sees them.
        boolean first = true;
        for (Component line : stack.getTooltipLines(tooltipContext, minecraft.player, TooltipFlag.NORMAL)) {
            if (!first) {
                lore.add(line.getString());
            }
            first = false;
        }
        stackJson.add("lore", lore);
        return stackJson;
    }
}
