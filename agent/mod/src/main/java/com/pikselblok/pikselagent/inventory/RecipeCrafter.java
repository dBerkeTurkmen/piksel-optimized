package com.pikselblok.pikselagent.inventory;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.version.ContainerClickType;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import org.jspecify.annotations.Nullable;

/**
 * Crafts the way a player clicking the recipe book does: the server moves the ingredients into the grid, then the
 * result is shift-clicked out. Runs on the caller's thread and hops to the client thread per step, because every step
 * waits for the server's answer. Only unlocked recipes can be placed this way, as for a real player.
 */
final class RecipeCrafter {
    private static final int RESULT_SLOT = 0;
    private static final int INVENTORY_GRID_SIZE = 2;
    private static final long SERVER_ANSWER_TIMEOUT_MILLIS = 2000;
    private static final long POLL_MILLIS = 25;

    private RecipeCrafter() {}

    private record CraftPlan(int containerId, RecipeDisplayId recipe, int resultCountPerCraft) {}

    static JsonObject craft(Minecraft minecraft, String requestedItemId, int requestedCount) {
        String itemId = requestedItemId.contains(":") ? requestedItemId : "minecraft:" + requestedItemId;
        int countBefore = ClientThread.call(() -> countInInventory(InventoryReader.requirePlayer(minecraft), itemId));
        int crafts = 0;
        String stopReason = "done";
        while (ClientThread.call(() -> countInInventory(InventoryReader.requirePlayer(minecraft), itemId))
                < countBefore + requestedCount) {
            CraftPlan plan = ClientThread.call(() -> planCraft(minecraft, itemId, true));
            if (plan == null) {
                stopReason = crafts == 0
                        ? ClientThread.call(() -> explainWhyNotCraftable(minecraft, itemId))
                        : "ran out of ingredients";
                break;
            }
            ClientThread.call(() -> {
                requireGameMode(minecraft).handlePlaceRecipe(plan.containerId(), plan.recipe(), false);
                return Boolean.TRUE;
            });
            if (!waitUntil(() -> GameVersionBridge.itemId(resultSlot(minecraft)).equals(itemId))) {
                stopReason = "the server did not fill the crafting grid";
                break;
            }
            ClientThread.call(() -> {
                LocalPlayer player = InventoryReader.requirePlayer(minecraft);
                GameVersionBridge.clickContainerSlot(requireGameMode(minecraft), plan.containerId(), RESULT_SLOT, 0,
                        ContainerClickType.QUICK_MOVE, player);
                return Boolean.TRUE;
            });
            crafts++;
            if (!waitUntil(() -> resultSlot(minecraft).isEmpty())) {
                stopReason = "the result stayed in the grid (inventory full?)";
                break;
            }
        }
        int countAfter = ClientThread.call(() -> countInInventory(InventoryReader.requirePlayer(minecraft), itemId));
        JsonObject result = new JsonObject();
        result.addProperty("item", itemId);
        result.addProperty("requested", requestedCount);
        result.addProperty("gained", countAfter - countBefore);
        result.addProperty("inInventory", countAfter);
        result.addProperty("crafts", crafts);
        result.addProperty("ok", countAfter - countBefore >= requestedCount);
        result.addProperty("stopReason", stopReason);
        return result;
    }

    private static @Nullable CraftPlan planCraft(Minecraft minecraft, String itemId, boolean mustBeCraftableNow) {
        LocalPlayer player = InventoryReader.requirePlayer(minecraft);
        AbstractContainerMenu menu = player.containerMenu;
        int gridSize;
        if (menu instanceof CraftingMenu) {
            gridSize = 3;
        } else if (menu instanceof InventoryMenu) {
            gridSize = INVENTORY_GRID_SIZE;
        } else {
            throw new IllegalStateException("close the open container first, or open a crafting table");
        }
        StackedItemContents contents = new StackedItemContents();
        player.getInventory().fillStackedContents(contents);
        ContextMap context = SlotDisplayContext.fromLevel(player.level());
        for (var collection : player.getRecipeBook().getCollections()) {
            for (RecipeDisplayEntry entry : collection.getRecipes()) {
                if (!fitsGrid(entry.display(), gridSize)) {
                    continue;
                }
                for (ItemStack resultStack : entry.resultItems(context)) {
                    if (GameVersionBridge.itemId(resultStack).equals(itemId)
                            && (!mustBeCraftableNow || entry.canCraft(contents))) {
                        return new CraftPlan(menu.containerId, entry.id(), resultStack.getCount());
                    }
                }
            }
        }
        return null;
    }

    private static String explainWhyNotCraftable(Minecraft minecraft, String itemId) {
        if (planCraft(minecraft, itemId, false) != null) {
            return "missing ingredients for " + itemId;
        }
        boolean onlyInBiggerGrid = InventoryReader.requirePlayer(minecraft).containerMenu instanceof InventoryMenu
                && anyUnlockedRecipeMakes(minecraft, itemId);
        return onlyInBiggerGrid
                ? itemId + " needs a crafting table: open one with /world/use_on_block first"
                : "no unlocked recipe makes " + itemId + " (recipes unlock when an ingredient is first picked up)";
    }

    private static boolean anyUnlockedRecipeMakes(Minecraft minecraft, String itemId) {
        LocalPlayer player = InventoryReader.requirePlayer(minecraft);
        ContextMap context = SlotDisplayContext.fromLevel(player.level());
        for (var collection : player.getRecipeBook().getCollections()) {
            for (RecipeDisplayEntry entry : collection.getRecipes()) {
                for (ItemStack resultStack : entry.resultItems(context)) {
                    if (GameVersionBridge.itemId(resultStack).equals(itemId)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean fitsGrid(RecipeDisplay display, int gridSize) {
        if (display instanceof ShapedCraftingRecipeDisplay shaped) {
            return shaped.width() <= gridSize && shaped.height() <= gridSize;
        }
        if (display instanceof ShapelessCraftingRecipeDisplay shapeless) {
            return shapeless.ingredients().size() <= gridSize * gridSize;
        }
        return false;
    }

    private static ItemStack resultSlot(Minecraft minecraft) {
        return ClientThread.call(
                () -> InventoryReader.requirePlayer(minecraft).containerMenu.getSlot(RESULT_SLOT).getItem().copy());
    }

    private static int countInInventory(LocalPlayer player, String itemId) {
        Inventory inventory = player.getInventory();
        int count = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (GameVersionBridge.itemId(stack).equals(itemId)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static boolean waitUntil(java.util.function.BooleanSupplier condition) {
        long deadline = System.currentTimeMillis() + SERVER_ANSWER_TIMEOUT_MILLIS;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }
            try {
                Thread.sleep(POLL_MILLIS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return condition.getAsBoolean();
    }

    private static MultiPlayerGameMode requireGameMode(Minecraft minecraft) {
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (gameMode == null) {
            throw new IllegalStateException("no game mode yet");
        }
        return gameMode;
    }
}
