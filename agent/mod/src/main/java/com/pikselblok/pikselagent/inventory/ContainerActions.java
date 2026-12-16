package com.pikselblok.pikselagent.inventory;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.ContainerClickType;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** Container clicks and inventory actions. Client thread only; clicks apply locally and are sent to the server. */
final class ContainerActions {
    private ContainerActions() {}

    static JsonObject move(Minecraft minecraft, int sourceSlot, int destinationSlot, int requestedCount) {
        LocalPlayer player = InventoryReader.requirePlayer(minecraft);
        AbstractContainerMenu menu = player.containerMenu;
        requireSlot(menu, sourceSlot);
        requireSlot(menu, destinationSlot);
        if (!menu.getCarried().isEmpty()) {
            throw new IllegalStateException("the cursor already holds an item; put it down with /inventory/move first");
        }
        ItemStack source = menu.getSlot(sourceSlot).getItem();
        if (source.isEmpty()) {
            throw new IllegalArgumentException("source slot " + sourceSlot + " is empty");
        }
        int sourceCount = source.getCount();
        JsonObject result = new JsonObject();
        result.add("movedItem", ItemStackJson.of(source));
        int effectiveCount = requestedCount <= 0 ? sourceCount : requestedCount;
        for (MoveClickPlan.SlotClick click : MoveClickPlan.plan(sourceSlot, destinationSlot, sourceCount, effectiveCount)) {
            click(minecraft, player, menu, click.menuSlot(), click.button(), ContainerClickType.PICKUP);
        }
        if (!menu.getCarried().isEmpty()) {
            click(minecraft, player, menu, sourceSlot, MoveClickPlan.BUTTON_PRIMARY, ContainerClickType.PICKUP);
        }
        result.add("source", InventorySlotJson.of(menu, sourceSlot, player));
        result.add("destination", InventorySlotJson.of(menu, destinationSlot, player));
        result.add("carried", ItemStackJson.of(menu.getCarried()));
        return result;
    }

    static JsonObject quickMove(Minecraft minecraft, int slot) {
        LocalPlayer player = InventoryReader.requirePlayer(minecraft);
        AbstractContainerMenu menu = player.containerMenu;
        requireSlot(menu, slot);
        JsonObject result = new JsonObject();
        result.add("before", InventorySlotJson.of(menu, slot, player));
        click(minecraft, player, menu, slot, MoveClickPlan.BUTTON_PRIMARY, ContainerClickType.QUICK_MOVE);
        result.add("after", InventorySlotJson.of(menu, slot, player));
        return result;
    }

    static JsonObject drop(Minecraft minecraft, int slot, boolean wholeStack) {
        LocalPlayer player = InventoryReader.requirePlayer(minecraft);
        AbstractContainerMenu menu = player.containerMenu;
        requireSlot(menu, slot);
        JsonObject result = new JsonObject();
        result.add("before", InventorySlotJson.of(menu, slot, player));
        // THROW button 0 drops one item, button 1 the whole stack.
        int button = wholeStack ? MoveClickPlan.BUTTON_SECONDARY : MoveClickPlan.BUTTON_PRIMARY;
        click(minecraft, player, menu, slot, button, ContainerClickType.THROW);
        result.add("after", InventorySlotJson.of(menu, slot, player));
        return result;
    }

    static JsonObject swapHands(Minecraft minecraft) {
        LocalPlayer player = InventoryReader.requirePlayer(minecraft);
        JsonObject result = new JsonObject();
        result.add("mainHandBefore", ItemStackJson.of(player.getMainHandItem()));
        result.add("offhandBefore", ItemStackJson.of(player.getOffhandItem()));
        player.connection.send(new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
        result.addProperty("note", "request sent; the server applies the swap, read /inventory a moment later");
        return result;
    }

    static JsonObject openInventory(Minecraft minecraft) {
        LocalPlayer player = InventoryReader.requirePlayer(minecraft);
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (gameMode == null) {
            throw new IllegalStateException("no game mode yet");
        }
        // Same branching as the inventory key: a ridden horse's inventory is opened by the server instead.
        if (gameMode.isServerControlledInventory()) {
            player.sendOpenInventory();
        } else if (player.hasInfiniteMaterials()) {
            GameVersionBridge.setScreen(minecraft, new CreativeModeInventoryScreen(
                    player, player.connection.enabledFeatures(), player.canUseGameMasterBlocks()));
        } else {
            GameVersionBridge.setScreen(minecraft, new InventoryScreen(player));
        }
        JsonObject result = new JsonObject();
        result.addProperty("requested", true);
        return result;
    }

    private static void click(
            Minecraft minecraft,
            LocalPlayer player,
            AbstractContainerMenu menu,
            int menuSlot,
            int button,
            ContainerClickType clickType) {
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (gameMode == null) {
            throw new IllegalStateException("no game mode yet");
        }
        GameVersionBridge.clickContainerSlot(gameMode, menu.containerId, menuSlot, button, clickType, player);
    }

    private static void requireSlot(AbstractContainerMenu menu, int menuSlot) {
        if (menuSlot < 0 || menuSlot >= menu.slots.size()) {
            throw new IllegalArgumentException(
                    "menu slot " + menuSlot + " outside 0.." + (menu.slots.size() - 1) + " of the open menu");
        }
    }
}
