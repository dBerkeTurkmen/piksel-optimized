package com.pikselblok.pikselagent.inventory;

import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import net.minecraft.client.Minecraft;

public final class InventoryRoutes {
    private InventoryRoutes() {}

    public static void register(RouteTable table) {
        Minecraft minecraft = Minecraft.getInstance();
        table.register("/inventory",
                "The player's own inventory (works with any screen open). Each slot has a semantic name (hotbar.0-8,"
                        + " main.0-26, armor.head/chest/legs/feet, offhand) and the menuSlot index to pass to"
                        + " /inventory/move, /inventory/quick_move, /inventory/drop and /click. Items carry id, count,"
                        + " name, durability, enchantments and lore. menuSlot numbers here are those of the always-"
                        + " present player menu (container id 0): use /inventory/container indices while a chest or"
                        + " similar is open. Empty slots are omitted unless includeEmpty is true.",
                JsonSchema.object()
                        .bool("includeEmpty", "List empty slots too (default false)", false)
                        .build(),
                true,
                request -> ClientThread.call(() ->
                        InventoryReader.readPlayerInventory(minecraft, request.optionalBoolean("includeEmpty", false))));
        table.register("/inventory/container",
                "The open container menu (chest, shulker box, merchant, server GUI...): open flag, menu id and type,"
                        + " title, its own slots (containerSlots) separated from the player's inventory part"
                        + " (playerSlots), and the item on the cursor. menuSlot values are the indices valid for"
                        + " /inventory/move, /inventory/quick_move and /inventory/drop while this menu is open."
                        + " Returns {\"open\": false} when no container is open. compact=true gives one text line per"
                        + " slot (menuSlot: item xCount \"name\" | lore lines) and hides decoration glass panes:"
                        + " use it to read server GUIs.",
                JsonSchema.object()
                        .bool("includeEmpty", "List empty slots too (default false; ignored when compact)", false)
                        .bool("compact", "One line per slot, decoration panes hidden (default false)", false)
                        .build(),
                true,
                request -> ClientThread.call(() -> InventoryReader.readOpenContainer(
                        minecraft,
                        request.optionalBoolean("includeEmpty", false),
                        request.optionalBoolean("compact", false))));
        table.register("/inventory/move",
                "Move items from one menu slot to another using real click sequences (pick up, place, return the"
                        + " remainder). The cursor must be empty. A different item at the destination is swapped into"
                        + " the source. Partial moves place one item per click, so keep count small (at most 64)."
                        + " Returns the source, destination and cursor afterwards.",
                JsonSchema.object()
                        .integer("fromSlot", "Menu slot to take from", true)
                        .integer("toSlot", "Menu slot to put into", true)
                        .integer("count", "Items to move; omit to move the whole stack", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> ContainerActions.move(
                        minecraft,
                        request.requiredInt("fromSlot"),
                        request.requiredInt("toSlot"),
                        request.optionalInt("count", 0))));
        table.register("/inventory/quick_move",
                "Shift-click a menu slot: the game moves the stack to the other part of the open menu (container to"
                        + " player inventory and back, armor, hotbar). Returns the slot before and after.",
                JsonSchema.object().integer("slot", "Menu slot to shift-click", true).build(), false,
                request -> ClientThread.call(() -> ContainerActions.quickMove(minecraft, request.requiredInt("slot"))));
        table.register("/inventory/drop",
                "Drop items from a menu slot into the world (like pressing Q over it). Returns the slot before and"
                        + " after.",
                JsonSchema.object()
                        .integer("slot", "Menu slot to drop from", true)
                        .bool("wholeStack", "Drop the entire stack instead of one item (default false)", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> ContainerActions.drop(
                        minecraft, request.requiredInt("slot"), request.optionalBoolean("wholeStack", false))));
        table.register("/inventory/swap_hands",
                "Swap the main-hand and offhand items (the F key). Sent to the server, which applies it a moment"
                        + " later.",
                JsonSchema.empty(), false, request -> ClientThread.call(() -> ContainerActions.swapHands(minecraft)));
        table.register("/craft",
                "Craft an item through the recipe book, like clicking the recipe: the server moves the ingredients,"
                        + " then the result is shift-clicked into the inventory, repeated until count more items are"
                        + " held. Uses the 2x2 inventory grid, or the 3x3 grid while a crafting table is open (open"
                        + " it with /world/use_on_block). Only unlocked recipes work, as for a player. Returns item,"
                        + " requested, gained, inInventory, crafts, ok and stopReason (why it stopped early).",
                JsonSchema.object()
                        .string("item", "Result item id, e.g. oak_planks, stick, crafting_table, wooden_pickaxe", true)
                        .integer("count", "How many more of the item to end up with (default 1)", false)
                        .build(),
                false,
                request -> RecipeCrafter.craft(
                        minecraft, request.requiredString("item"), Math.max(1, request.optionalInt("count", 1))));
        table.register("/inventory/open",
                "Open the player's inventory screen like the inventory key (creative screen in creative mode; asks"
                        + " the server for the horse inventory when riding one).",
                JsonSchema.empty(), false,
                request -> ClientThread.call(() -> ContainerActions.openInventory(minecraft)));
    }
}
