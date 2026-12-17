package com.pikselblok.pikselagent.input;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.input.mixin.ContainerScreenPositionAccessor;
import com.pikselblok.pikselagent.inventory.ItemStackJson;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Container slots in GUI coordinates, and the slot under a point. Client thread only. */
final class ContainerSlots {
    private static final int SLOT_SIZE = 16;

    private ContainerSlots() {}

    static JsonArray read(AbstractContainerScreen<?> screen) {
        ContainerScreenPositionAccessor position = (ContainerScreenPositionAccessor) screen;
        JsonArray slots = new JsonArray();
        for (Slot slot : screen.getMenu().slots) {
            JsonObject slotJson = new JsonObject();
            slotJson.addProperty("slot", slot.index);
            slotJson.addProperty("x", position.pikselblok$leftPos() + slot.x);
            slotJson.addProperty("y", position.pikselblok$topPos() + slot.y);
            slotJson.addProperty("width", SLOT_SIZE);
            slotJson.addProperty("height", SLOT_SIZE);
            slotJson.addProperty("active", slot.isActive());
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty()) {
                slotJson.add("item", ItemStackJson.of(stack));
            }
            slots.add(slotJson);
        }
        return slots;
    }

    /** Vanilla's hit area is one pixel larger than the 16 px icon on every side (AbstractContainerScreen.isHovering). */
    static @Nullable Slot slotAt(AbstractContainerScreen<?> screen, double x, double y) {
        ContainerScreenPositionAccessor position = (ContainerScreenPositionAccessor) screen;
        for (Slot slot : screen.getMenu().slots) {
            int left = position.pikselblok$leftPos() + slot.x;
            int top = position.pikselblok$topPos() + slot.y;
            if (slot.isActive() && x >= left - 1 && x < left + SLOT_SIZE + 1 && y >= top - 1 && y < top + SLOT_SIZE + 1) {
                return slot;
            }
        }
        return null;
    }

    /** The slot with its item and the item tooltip lines the game would show when hovering it. */
    static JsonObject describe(Minecraft minecraft, Slot slot) {
        JsonObject json = new JsonObject();
        json.addProperty("slot", slot.index);
        ItemStack stack = slot.getItem();
        json.add("item", ItemStackJson.of(stack));
        if (!stack.isEmpty()) {
            JsonArray tooltip = new JsonArray();
            for (Component line : Screen.getTooltipFromItem(minecraft, stack)) {
                tooltip.add(line.getString());
            }
            json.add("tooltip", tooltip);
        }
        return json;
    }
}
