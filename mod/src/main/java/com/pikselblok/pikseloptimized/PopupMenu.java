package com.pikselblok.pikseloptimized;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import org.jspecify.annotations.Nullable;

/** A drop-down list under a toolbar chip: sort order, game mode, filters. Picking an item keeps it open for toggles. */
final class PopupMenu {
    /** checked: null for a plain choice, true or false for a toggle shown with a box. */
    record Item(String label, @Nullable Boolean checked, boolean selected, Runnable action) {}

    private static final int ITEM_HEIGHT = 12;
    private static final int PADDING = 4;

    private final int anchorLeft;
    private final int anchorTop;
    private final boolean closeOnPick;
    private final List<Item> items;
    private int drawnLeft;
    private int drawnTop;
    private int drawnRight;
    private int drawnBottom;

    PopupMenu(int anchorLeft, int anchorTop, boolean closeOnPick, List<Item> items) {
        this.anchorLeft = anchorLeft;
        this.anchorTop = anchorTop;
        this.closeOnPick = closeOnPick;
        this.items = items;
    }

    boolean closesOnPick() {
        return closeOnPick;
    }

    /** Whether the point is on the menu as drawn in the last frame. */
    boolean contains(double x, double y) {
        return x >= drawnLeft && x < drawnRight && y >= drawnTop && y < drawnBottom;
    }

    void draw(BrowserCanvas canvas, ClickTargets targets, int screenWidth, int screenHeight) {
        Font font = Minecraft.getInstance().font;
        int width = 0;
        for (Item item : items) {
            width = Math.max(width, font.width(prefix(item) + item.label()));
        }
        width += PADDING * 2;
        int height = items.size() * ITEM_HEIGHT + PADDING;
        int left = Math.max(2, Math.min(anchorLeft, screenWidth - width - 2));
        int top = Math.max(2, Math.min(anchorTop, screenHeight - height - 2));
        drawnLeft = left;
        drawnTop = top;
        drawnRight = left + width;
        drawnBottom = top + height;
        // Swallows clicks on the menu's padding, so they do not reach what lies under the menu.
        targets.add(left, top, left + width, top + height, () -> {});
        canvas.fill(left - 1, top - 1, left + width + 1, top + height + 1, BrowserColors.POPUP_BORDER);
        canvas.fill(left, top, left + width, top + height, BrowserColors.POPUP_BACKGROUND);
        int y = top + PADDING / 2;
        for (Item item : items) {
            boolean hovered = targets.isHovered(left, y, left + width, y + ITEM_HEIGHT, canvas);
            if (hovered) {
                canvas.fill(left, y, left + width, y + ITEM_HEIGHT, BrowserColors.ROW_HOVER);
            }
            int color = item.selected() ? BrowserColors.ACCENT : BrowserColors.TEXT;
            canvas.text(prefix(item) + item.label(), left + PADDING, y + 2, color);
            targets.add(left, y, left + width, y + ITEM_HEIGHT, item.action());
            y += ITEM_HEIGHT;
        }
    }

    private static String prefix(Item item) {
        if (item.checked() == null) {
            return item.selected() ? "▶ " : "   ";
        }
        return item.checked() ? "☑ " : "☐ ";
    }
}
