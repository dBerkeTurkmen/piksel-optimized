package com.pikselblok.pikseloptimized;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/** The scrolling server list. Only rows inside the view are drawn, so the list size does not matter. */
final class ServerListView {
    private static final int DETAILED_ROW_HEIGHT = 36;
    private static final int COMPACT_ROW_HEIGHT = 22;
    private static final int SCROLLBAR_WIDTH = 4;

    private int left;
    private int top;
    private int right;
    private int bottom;
    private double scroll;
    private boolean draggingScrollbar;

    void setBounds(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    static int rowHeight() {
        return ServerBrowser.CONFIG.compactRows ? COMPACT_ROW_HEIGHT : DETAILED_ROW_HEIGHT;
    }

    boolean contains(double x, double y) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    void draw(BrowserCanvas canvas, List<ServerData> shown, @Nullable ServerData selected, ServerIcons icons,
            String emptyText) {
        clampScroll(shown.size());
        canvas.fill(left, top, right, bottom, BrowserColors.PANEL);
        if (shown.isEmpty()) {
            Font font = Minecraft.getInstance().font;
            canvas.text(emptyText, (left + right - font.width(emptyText)) / 2, top + 20, BrowserColors.TEXT_DIM);
            return;
        }
        int rowHeight = rowHeight();
        int first = (int) (scroll / rowHeight);
        canvas.startClip(left, top, right, bottom);
        for (int index = first; index < shown.size(); index++) {
            int rowTop = top + index * rowHeight - (int) scroll;
            if (rowTop >= bottom) {
                break;
            }
            ServerData server = shown.get(index);
            boolean hovered = canvas.mouseY() >= Math.max(rowTop, top) && canvas.mouseY() < Math.min(rowTop + rowHeight, bottom)
                    && canvas.mouseX() >= left && canvas.mouseX() < right - SCROLLBAR_WIDTH;
            if (server == selected) {
                canvas.fill(left, rowTop, right, rowTop + rowHeight, BrowserColors.ROW_SELECTED);
            } else if (hovered) {
                canvas.fill(left, rowTop, right, rowTop + rowHeight, BrowserColors.ROW_HOVER);
            }
            ServerRowPainter.draw(canvas, server, icons, left + 2, rowTop, right - SCROLLBAR_WIDTH - 3, rowHeight, hovered);
        }
        canvas.endClip();
        drawScrollbar(canvas, shown.size());
    }

    private void drawScrollbar(BrowserCanvas canvas, int rowCount) {
        int contentHeight = rowCount * rowHeight();
        int viewHeight = bottom - top;
        if (contentHeight <= viewHeight) {
            return;
        }
        int thumbHeight = Math.max(16, viewHeight * viewHeight / contentHeight);
        int thumbTop = top + (int) ((viewHeight - thumbHeight) * scroll / (contentHeight - viewHeight));
        canvas.fill(right - SCROLLBAR_WIDTH, thumbTop, right, thumbTop + thumbHeight, BrowserColors.SCROLLBAR);
    }

    @Nullable ServerData rowAt(double x, double y, List<ServerData> shown) {
        if (!contains(x, y) || x >= right - SCROLLBAR_WIDTH) {
            return null;
        }
        int index = (int) ((y - top + scroll) / rowHeight());
        return index >= 0 && index < shown.size() ? shown.get(index) : null;
    }

    /** True when the press landed on the scrollbar strip; the drag then moves the list. */
    boolean startScrollbarDrag(double x, double y, int rowCount) {
        draggingScrollbar = contains(x, y) && x >= right - SCROLLBAR_WIDTH && rowCount * rowHeight() > bottom - top;
        if (draggingScrollbar) {
            dragScrollbar(y, rowCount);
        }
        return draggingScrollbar;
    }

    boolean dragScrollbar(double y, int rowCount) {
        if (!draggingScrollbar) {
            return false;
        }
        double fraction = (y - top) / Math.max(1, bottom - top);
        scroll = fraction * (rowCount * rowHeight() - (bottom - top));
        clampScroll(rowCount);
        return true;
    }

    void stopScrollbarDrag() {
        draggingScrollbar = false;
    }

    void scrollBy(double pixels, int rowCount) {
        scroll += pixels;
        clampScroll(rowCount);
    }

    void scrollToTop() {
        scroll = 0;
    }

    void ensureVisible(int index, int rowCount) {
        int rowHeight = rowHeight();
        int rowTop = index * rowHeight;
        if (rowTop < scroll) {
            scroll = rowTop;
        } else if (rowTop + rowHeight > scroll + (bottom - top)) {
            scroll = rowTop + rowHeight - (bottom - top);
        }
        clampScroll(rowCount);
    }

    private void clampScroll(int rowCount) {
        int maxScroll = Math.max(0, rowCount * rowHeight() - (bottom - top));
        scroll = Math.max(0, Math.min(scroll, maxScroll));
    }

    static List<FormattedCharSequence> motdLines(ServerData server, int width) {
        return server.motd == null ? List.of() : Minecraft.getInstance().font.split(server.motd, width);
    }
}
