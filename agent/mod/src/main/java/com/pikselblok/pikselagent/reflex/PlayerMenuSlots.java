package com.pikselblok.pikselagent.reflex;

/** Maps Inventory indices (0-8 hotbar, 9-35 main) to the slot numbers of the player's own inventory menu. */
final class PlayerMenuSlots {
    static final int OFFHAND_SWAP_BUTTON = 40;
    static final int HOTBAR_SIZE = 9;
    static final int MAIN_INVENTORY_END = 36;

    private static final int HOTBAR_MENU_START = 36;
    private static final int ARMOR_MENU_START = 5;
    private static final int ARMOR_PIECES = 4;

    private PlayerMenuSlots() {}

    static int ofInventoryIndex(int inventoryIndex) {
        if (inventoryIndex < 0 || inventoryIndex >= MAIN_INVENTORY_END) {
            throw new IllegalArgumentException("not a hotbar or main inventory index: " + inventoryIndex);
        }
        return inventoryIndex < HOTBAR_SIZE ? inventoryIndex + HOTBAR_MENU_START : inventoryIndex;
    }

    /** Armor menu slot by body part: 0 head, 1 chest, 2 legs, 3 feet. */
    static int ofArmorPiece(int piece) {
        if (piece < 0 || piece >= ARMOR_PIECES) {
            throw new IllegalArgumentException("armor piece must be 0-3: " + piece);
        }
        return ARMOR_MENU_START + piece;
    }
}
