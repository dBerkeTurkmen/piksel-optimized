package com.pikselblok.pikseloptimized;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ServerData;
import org.jspecify.annotations.Nullable;

/** The tab row and the chips next to the search box (sort, game mode, filters), with their drop-down menus. */
final class BrowserToolbar {
    static final int TAB_TOP = 5;
    static final int TAB_HEIGHT = 14;
    static final int TOOL_TOP = 23;
    static final int TOOL_HEIGHT = 16;
    private static final int TAB_GAP = 10;
    private static final int CHIP_GAP = 3;

    private BrowserToolbar() {}

    /** Draws the tabs centered in [left, right); a tab click calls onTab. */
    static void drawTabs(BrowserCanvas canvas, ClickTargets targets, List<ServerData> servers, int left, int right,
            Map<ChipMenu, Integer> anchors, Consumer<BrowserTab> onTab) {
        Font font = Minecraft.getInstance().font;
        Map<BrowserTab, String> labels = new EnumMap<>(BrowserTab.class);
        int width = 0;
        for (BrowserTab tab : BrowserTab.values()) {
            labels.put(tab, withTotal(tab, servers));
            width += font.width(labels.get(tab)) + TAB_GAP;
        }
        // Narrow screens (GUI scale 4 on 1080p and smaller) drop the player totals rather than cutting labels.
        if (width - TAB_GAP > right - left) {
            width = 0;
            for (BrowserTab tab : BrowserTab.values()) {
                labels.put(tab, shortLabel(tab));
                width += font.width(shortLabel(tab)) + TAB_GAP;
            }
        }
        int x = left + Math.max(0, (right - left - (width - TAB_GAP)) / 2);
        for (BrowserTab tab : BrowserTab.values()) {
            String label = labels.get(tab);
            int labelWidth = font.width(label);
            boolean active = tab == ServerBrowser.CONFIG.tab;
            boolean hovered = targets.isHovered(x - 3, TAB_TOP, x + labelWidth + 3, TAB_TOP + TAB_HEIGHT, canvas);
            int color = active ? BrowserColors.TEXT : hovered ? BrowserColors.ACCENT : BrowserColors.TEXT_DIM;
            canvas.text(label, x, TAB_TOP + 2, color);
            if (active) {
                canvas.fill(x - 1, TAB_TOP + TAB_HEIGHT - 2, x + labelWidth + 1, TAB_TOP + TAB_HEIGHT, BrowserColors.TAB_UNDERLINE);
            }
            targets.add(x - TAB_GAP / 2, TAB_TOP, x + labelWidth + TAB_GAP / 2, TAB_TOP + TAB_HEIGHT, () -> onTab.accept(tab));
            if (tab == BrowserTab.REGION) {
                anchors.put(ChipMenu.REGION, x - 3);
            }
            x += labelWidth + TAB_GAP;
        }
    }

    private static String withTotal(BrowserTab tab, List<ServerData> servers) {
        return switch (tab) {
            case ALL -> tab.label + " " + PlayerCountFormat.compact(ServerBrowser.tabTotal(servers, tab));
            case REGION -> ServerBrowser.CONFIG.region.label + " "
                    + PlayerCountFormat.compact(ServerBrowser.tabTotal(servers, tab)) + " ▾";
            default -> tab.label;
        };
    }

    private static String shortLabel(BrowserTab tab) {
        return tab == BrowserTab.REGION ? ServerBrowser.CONFIG.region.label + " ▾" : tab.label;
    }

    /**
     * The chips from the right edge leftwards; returns their left edge, where the search box has to end. Each chip's
     * left edge goes into anchors, for placing its menu.
     */
    static int drawChips(BrowserCanvas canvas, ClickTargets targets, int right, Map<ChipMenu, Integer> anchors,
            Consumer<ChipMenu> onChip) {
        Font font = Minecraft.getInstance().font;
        int activeFilters = activeFilterCount();
        List<Chip> chips = List.of(
                new Chip(ChipMenu.SORT, "Sort: " + ServerBrowser.CONFIG.sort.label + " ▾", false),
                new Chip(ChipMenu.MODE, "Mode: " + modeLabel(ServerBrowser.CONFIG.modeFilter) + " ▾",
                        ServerBrowser.CONFIG.modeFilter != null),
                new Chip(ChipMenu.FILTER, activeFilters == 0 ? "Filter ▾" : "Filter (" + activeFilters + ") ▾", activeFilters > 0));
        int x = right;
        for (int index = chips.size() - 1; index >= 0; index--) {
            Chip chip = chips.get(index);
            int width = font.width(chip.label()) + 10;
            x -= width;
            boolean hovered = targets.isHovered(x, TOOL_TOP, x + width, TOOL_TOP + TOOL_HEIGHT, canvas);
            int background = chip.active() || hovered ? BrowserColors.CHIP_ACTIVE : BrowserColors.CHIP;
            canvas.fill(x, TOOL_TOP, x + width, TOOL_TOP + TOOL_HEIGHT, background);
            canvas.text(chip.label(), x + 5, TOOL_TOP + 4, BrowserColors.TEXT);
            targets.add(x, TOOL_TOP, x + width, TOOL_TOP + TOOL_HEIGHT, () -> onChip.accept(chip.menu()));
            anchors.put(chip.menu(), x);
            x -= CHIP_GAP;
        }
        return x;
    }

    enum ChipMenu {
        REGION,
        SORT,
        MODE,
        FILTER
    }

    private record Chip(ChipMenu menu, String label, boolean active) {}

    static String modeLabel(@Nullable GameMode mode) {
        return mode == null ? "All" : mode.label;
    }

    private static int activeFilterCount() {
        BrowserConfig config = ServerBrowser.CONFIG;
        int count = 0;
        for (boolean active : new boolean[] {config.hideOffline, config.hideFull, config.onlyJoinable, config.showSuspicious}) {
            if (active) {
                count++;
            }
        }
        return count;
    }

    /** Built again every frame, so checkboxes and counts always show the current state. */
    static PopupMenu menu(ChipMenu menu, int anchorLeft, List<ServerData> servers, Runnable changed) {
        BrowserConfig config = ServerBrowser.CONFIG;
        int top = menu == ChipMenu.REGION ? TAB_TOP + TAB_HEIGHT + 1 : TOOL_TOP + TOOL_HEIGHT + 1;
        List<PopupMenu.Item> items = new ArrayList<>();
        switch (menu) {
            case REGION -> {
                for (ServerCategory region : ServerCategory.regions()) {
                    String label = region.label + " · " + PlayerCountFormat.compact(ServerBrowser.regionTotal(servers, region));
                    items.add(new PopupMenu.Item(label, null, region == config.region, () -> {
                        config.region = region;
                        config.tab = BrowserTab.REGION;
                        changed.run();
                    }));
                }
            }
            case SORT -> {
                for (SortMode sort : SortMode.values()) {
                    items.add(new PopupMenu.Item(sort.label, null, sort == config.sort, () -> {
                        config.sort = sort;
                        changed.run();
                    }));
                }
            }
            case MODE -> {
                Map<GameMode, Integer> counts = new EnumMap<>(GameMode.class);
                int all = 0;
                for (ServerData server : servers) {
                    if (ServerBrowser.passesFiltersExceptMode(server)) {
                        all++;
                        ServerBrowser.facts(server).modes().forEach(mode -> counts.merge(mode, 1, Integer::sum));
                    }
                }
                items.add(new PopupMenu.Item("All (" + all + ")", null, config.modeFilter == null, () -> {
                    config.modeFilter = null;
                    changed.run();
                }));
                for (GameMode mode : GameMode.values()) {
                    int count = counts.getOrDefault(mode, 0);
                    if (count > 0 || mode == config.modeFilter) {
                        items.add(new PopupMenu.Item(mode.label + " (" + count + ")", null, mode == config.modeFilter, () -> {
                            config.modeFilter = mode;
                            changed.run();
                        }));
                    }
                }
            }
            case FILTER -> {
                items.add(toggle("Hide offline", config.hideOffline, () -> config.hideOffline = !config.hideOffline, changed));
                items.add(toggle("Hide full", config.hideFull, () -> config.hideFull = !config.hideFull, changed));
                items.add(toggle("Only joinable", config.onlyJoinable, () -> config.onlyJoinable = !config.onlyJoinable, changed));
                items.add(toggle("Show suspicious", config.showSuspicious, () -> config.showSuspicious = !config.showSuspicious, changed));
                items.add(toggle("Compact rows", config.compactRows, () -> config.compactRows = !config.compactRows, changed));
            }
        }
        return new PopupMenu(anchorLeft, top, menu != ChipMenu.FILTER, items);
    }

    private static PopupMenu.Item toggle(String label, boolean checked, Runnable flip, Runnable changed) {
        return new PopupMenu.Item(label, checked, false, () -> {
            flip.run();
            changed.run();
        });
    }
}
