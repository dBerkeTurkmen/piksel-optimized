package com.pikselblok.pikselagent.inventory;

/** Semantic names for slots of the player's own inventory container (indices as in {@code Inventory}). */
public final class PlayerSlotNames {
    private static final int HOTBAR_SIZE = 9;
    private static final int MAIN_END = 36;
    private static final int OFFHAND_INDEX = 40;
    private static final String[] ARMOR_NAMES = {"armor.feet", "armor.legs", "armor.chest", "armor.head"};

    private PlayerSlotNames() {}

    public static String ofInventoryIndex(int inventoryIndex) {
        if (inventoryIndex < 0) {
            throw new IllegalArgumentException("negative inventory index " + inventoryIndex);
        }
        if (inventoryIndex < HOTBAR_SIZE) {
            return "hotbar." + inventoryIndex;
        }
        if (inventoryIndex < MAIN_END) {
            return "main." + (inventoryIndex - HOTBAR_SIZE);
        }
        if (inventoryIndex < OFFHAND_INDEX) {
            return ARMOR_NAMES[inventoryIndex - MAIN_END];
        }
        if (inventoryIndex == OFFHAND_INDEX) {
            return "offhand";
        }
        return "extra." + inventoryIndex;
    }

    public static String groupOfInventoryIndex(int inventoryIndex) {
        String name = ofInventoryIndex(inventoryIndex);
        int dot = name.indexOf('.');
        return dot < 0 ? name : name.substring(0, dot);
    }
}
