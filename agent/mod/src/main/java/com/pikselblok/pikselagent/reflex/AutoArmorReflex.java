package com.pikselblok.pikselagent.reflex;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.reflex.ArmorScoring.ArmorStats;
import com.pikselblok.pikselagent.version.ContainerClickType;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Wears the best armor in the inventory: an empty slot takes any piece, a worn piece is replaced by a better one. */
final class AutoArmorReflex {
    private static final EquipmentSlot[] ARMOR_SLOTS =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final int CHECK_INTERVAL_TICKS = 10;
    private static final int SETTLE_TICKS = 10;
    private static final int FAILURES_BEFORE_SKIPPING_SLOT = 2;
    private static final int SKIP_SLOT_TICKS = 600;
    private static final String ELYTRA_ID = "minecraft:elytra";

    private final ReflexLog log;
    private boolean enabled;
    private int ticksUntilCheck;
    private int piecesEquipped;
    private final int[] failuresPerSlot = new int[ARMOR_SLOTS.length];
    private final int[] skipTicksPerSlot = new int[ARMOR_SLOTS.length];
    private int lastAttemptSlot = -1;
    private ItemStack lastAttemptWorn = ItemStack.EMPTY;

    AutoArmorReflex(ReflexLog log) {
        this.log = log;
    }

    void configure(boolean enable) {
        enabled = enable;
    }

    JsonObject settings() {
        JsonObject json = new JsonObject();
        json.addProperty("enabled", enabled);
        json.addProperty("piecesEquipped", piecesEquipped);
        return json;
    }

    void onEndTick(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (!enabled || player == null || gameMode == null || player.isDeadOrDying()) {
            return;
        }
        for (int slot = 0; slot < skipTicksPerSlot.length; slot++) {
            if (skipTicksPerSlot[slot] > 0) {
                skipTicksPerSlot[slot]--;
            }
        }
        if (--ticksUntilCheck > 0) {
            return;
        }
        ticksUntilCheck = CHECK_INTERVAL_TICKS;
        if (GameVersionBridge.currentScreen(minecraft) != null || !(player.containerMenu instanceof InventoryMenu)) {
            return;
        }
        checkLastAttempt(player);
        for (int piece = 0; piece < ARMOR_SLOTS.length; piece++) {
            if (skipTicksPerSlot[piece] == 0 && tryUpgrade(player, gameMode, piece)) {
                ticksUntilCheck = SETTLE_TICKS;
                return;
            }
        }
    }

    // An attempt that left the worn item unchanged (curse of binding, server refused) must not repeat every pass.
    private void checkLastAttempt(LocalPlayer player) {
        if (lastAttemptSlot < 0) {
            return;
        }
        int slot = lastAttemptSlot;
        lastAttemptSlot = -1;
        if (!ItemStack.matches(player.getItemBySlot(ARMOR_SLOTS[slot]), lastAttemptWorn)) {
            failuresPerSlot[slot] = 0;
            return;
        }
        if (++failuresPerSlot[slot] >= FAILURES_BEFORE_SKIPPING_SLOT) {
            failuresPerSlot[slot] = 0;
            skipTicksPerSlot[slot] = SKIP_SLOT_TICKS;
            log.add("armor swap for " + ARMOR_SLOTS[slot].getName() + " has no effect; skipping that slot for 30 s");
        }
    }

    private boolean tryUpgrade(LocalPlayer player, MultiPlayerGameMode gameMode, int piece) {
        EquipmentSlot equipmentSlot = ARMOR_SLOTS[piece];
        ItemStack worn = player.getItemBySlot(equipmentSlot);
        if (!worn.isEmpty() && GameVersionBridge.itemId(worn).equals(ELYTRA_ID)) {
            return false;
        }
        @Nullable ArmorStats wornStats = worn.isEmpty() ? null : ArmorStatsReader.statsOf(worn);
        Inventory inventory = player.getInventory();
        int bestIndex = -1;
        ArmorStats bestStats = wornStats;
        for (int index = 0; index < PlayerMenuSlots.MAIN_INVENTORY_END; index++) {
            ItemStack candidate = inventory.getItem(index);
            if (candidate.isEmpty() || ArmorStatsReader.armorSlotOf(candidate) != equipmentSlot) {
                continue;
            }
            ArmorStats stats = ArmorStatsReader.statsOf(candidate);
            if (ArmorScoring.isUpgrade(stats, bestStats)) {
                bestIndex = index;
                bestStats = stats;
            }
        }
        if (bestIndex < 0) {
            return false;
        }
        String candidateId = GameVersionBridge.itemId(inventory.getItem(bestIndex));
        swapIn(player, gameMode, piece, bestIndex);
        lastAttemptSlot = piece;
        lastAttemptWorn = worn.copy();
        piecesEquipped++;
        log.add("equipping " + candidateId + " (" + equipmentSlot.getName() + ")"
                + (worn.isEmpty() ? "" : ", replacing " + GameVersionBridge.itemId(worn)));
        return true;
    }

    /**
     * A hotbar piece swaps straight into the armor slot. A main-inventory piece is first swapped into the selected
     * hotbar slot and the old armor goes back to the main slot afterwards, so the held item is never displaced.
     */
    private static void swapIn(LocalPlayer player, MultiPlayerGameMode gameMode, int piece, int inventoryIndex) {
        int containerId = player.inventoryMenu.containerId;
        int armorMenuSlot = PlayerMenuSlots.ofArmorPiece(piece);
        if (inventoryIndex < PlayerMenuSlots.HOTBAR_SIZE) {
            GameVersionBridge.clickContainerSlot(gameMode, containerId, armorMenuSlot, inventoryIndex, ContainerClickType.SWAP, player);
            return;
        }
        int selectedHotbar = player.getInventory().getSelectedSlot();
        int mainMenuSlot = PlayerMenuSlots.ofInventoryIndex(inventoryIndex);
        GameVersionBridge.clickContainerSlot(gameMode, containerId, mainMenuSlot, selectedHotbar, ContainerClickType.SWAP, player);
        GameVersionBridge.clickContainerSlot(gameMode, containerId, armorMenuSlot, selectedHotbar, ContainerClickType.SWAP, player);
        GameVersionBridge.clickContainerSlot(gameMode, containerId, mainMenuSlot, selectedHotbar, ContainerClickType.SWAP, player);
    }
}
