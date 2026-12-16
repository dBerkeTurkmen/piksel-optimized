package com.pikselblok.pikseloptimized;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Replaces the vanilla multiplayer screen with one centered column: tabs, search and filter chips, the server list,
 * then the action buttons. Right-clicking a row opens its menu (favorite, copy address, region, edit, delete).
 * Version-independent; VersionedServerBrowserScreen adds the draw entry point of each Minecraft version. Server
 * management (add, edit, delete, direct join) is ServerListActions.
 */
public abstract class ServerBrowserScreen extends Screen {
    private static final int MARGIN = 6;
    private static final int FOOTER_HEIGHT = 48;
    private static final int MAX_COLUMN_WIDTH = 480;
    private static final int TICKS_PER_REARRANGE = 20;
    private static final int RIGHT_BUTTON = 1;

    final Screen lastScreen;
    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private final ServerPingScheduler scheduler = new ServerPingScheduler();
    private final ServerIcons icons = new ServerIcons();
    private final ServerListView listView = new ServerListView();
    private final ClickTargets targets = new ClickTargets();
    private final LanServers lanServers = new LanServers();
    private final Map<BrowserToolbar.ChipMenu, Integer> chipAnchors = new EnumMap<>(BrowserToolbar.ChipMenu.class);
    // Created in init(): handing out "this" from a field initializer lets it escape before the subclass is built.
    private @Nullable ServerListActions actions;
    private @Nullable ServerList servers;
    private List<ServerData> shown = List.of();
    @Nullable ServerData selected;
    private BrowserToolbar.@Nullable ChipMenu openMenu;
    private @Nullable PopupMenu drawnMenu;
    private @Nullable ServerRowMenu rowMenu;
    private @Nullable EditBox searchBox;
    private @Nullable Button joinButton;
    private @Nullable Button editButton;
    private @Nullable Button deleteButton;
    private int ticks;

    protected ServerBrowserScreen(Screen lastScreen) {
        super(Component.translatable("multiplayer.title"));
        this.lastScreen = lastScreen;
    }

    private ServerListActions actions() {
        if (actions == null) {
            actions = new ServerListActions(this);
        }
        return actions;
    }

    @Override
    protected void init() {
        if (servers == null || SharedServerList.changedByAnotherClient()) {
            reloadServers();
        }
        lanServers.start();
        ProtocolFallback.onServerListOpened();
        EditBox search = new EditBox(font, MARGIN, BrowserToolbar.TOOL_TOP, 100, BrowserToolbar.TOOL_HEIGHT, Component.literal("Search"));
        search.setHint(Component.literal("Search: name, address, MOTD"));
        search.setValue(ServerBrowser.search);
        search.setResponder(text -> {
            ServerBrowser.search = text;
            listView.scrollToTop();
            rearrange();
        });
        searchBox = addRenderableWidget(search);
        addFooterButtons();
        rearrange();
    }

    private void addFooterButtons() {
        List<Button> top = new ArrayList<>();
        joinButton = button(top, "Join", () -> {
            if (selected != null) {
                actions().join(selected);
            }
        });
        button(top, "Direct connect", () -> actions().directJoin());
        button(top, "Add server", () -> actions().add());
        if (ViaFabricPlusBridge.isLoaded()) {
            button(top, "ViaFabricPlus", () -> ViaFabricPlusBridge.openScreen(this));
        }
        List<Button> bottom = new ArrayList<>();
        editButton = button(bottom, "Edit", () -> {
            if (selected != null) {
                actions().edit(selected);
            }
        });
        deleteButton = button(bottom, "Delete", () -> {
            if (selected != null) {
                actions().delete(selected);
            }
        });
        button(bottom, "Refresh", this::refresh);
        button(bottom, "Classic list", () -> actions().openVanillaList());
        button(bottom, "Back", this::onClose);
        layoutButtonRow(top, height - FOOTER_HEIGHT + 2);
        layoutButtonRow(bottom, height - FOOTER_HEIGHT + 25);
        updateButtons();
    }

    private Button button(List<Button> row, String label, Runnable action) {
        Button button = addRenderableWidget(Button.builder(Component.literal(label), pressed -> action.run()).build());
        row.add(button);
        return button;
    }

    private int columnLeft() {
        return (width - columnWidth()) / 2;
    }

    private int columnWidth() {
        return Math.min(width - MARGIN * 2, MAX_COLUMN_WIDTH);
    }

    private void layoutButtonRow(List<Button> row, int y) {
        int buttonWidth = (columnWidth() - 4 * (row.size() - 1)) / row.size();
        int x = columnLeft();
        int right = x + columnWidth();
        for (Button button : row) {
            // The last button takes the rounding remainder, so both rows end at the list's right edge.
            button.setWidth(button == row.get(row.size() - 1) ? right - x : buttonWidth);
            button.setX(x);
            button.setY(y);
            x += buttonWidth + 4;
        }
    }

    private void updateButtons() {
        boolean saved = selected != null && !selected.isLan();
        if (joinButton != null) {
            joinButton.active = selected != null;
        }
        if (editButton != null) {
            editButton.active = saved;
        }
        if (deleteButton != null) {
            deleteButton.active = saved;
        }
    }

    void reloadServers() {
        ServerList list = new ServerList(minecraft);
        list.load();
        servers = list;
        String selectedKey = selected == null ? null : ServerBrowser.key(selected);
        selected = null;
        for (ServerData server : allServers()) {
            if (ServerBrowser.key(server).equals(selectedKey)) {
                selected = server;
            }
        }
        // Before the first frame, so rows show their cached counts at once instead of "pinging".
        scheduler.tick(this, pinger, list, allServers(), List.of());
    }

    ServerList servers() {
        if (servers == null) {
            reloadServers();
        }
        return Objects.requireNonNull(servers);
    }

    private List<ServerData> allServers() {
        List<ServerData> all = new ArrayList<>();
        ServerList list = servers();
        for (int index = 0; index < list.size(); index++) {
            all.add(list.get(index));
        }
        all.addAll(lanServers.servers());
        return all;
    }

    void rearrange() {
        shown = ServerBrowser.arrange(allServers());
        if (selected != null && !shown.contains(selected)) {
            selected = null;
        }
        updateButtons();
    }

    private void refresh() {
        reloadServers();
        rearrange();
    }

    void select(@Nullable ServerData server) {
        selected = server;
        updateButtons();
    }

    @Override
    public void tick() {
        super.tick();
        lanServers.tick();
        scheduler.tick(this, pinger, servers(), allServers(), shown);
        pinger.tick();
        // Re-sorting under the cursor would move the row the user is about to click.
        if (++ticks % TICKS_PER_REARRANGE == 0 && !listView.contains(lastMouseX, lastMouseY)) {
            rearrange();
        }
    }

    private double lastMouseX;
    private double lastMouseY;

    @Override
    public void mouseMoved(double x, double y) {
        lastMouseX = x;
        lastMouseY = y;
        super.mouseMoved(x, y);
    }

    @Override
    public void removed() {
        lanServers.stop();
        pinger.removeAll();
        icons.close();
        ServerStatusCache.saveIfChanged();
        PlayerHistory.saveIfChanged();
    }

    @Override
    public void onClose() {
        VersionedScreens.setScreen(minecraft, lastScreen);
    }

    /** Draws everything except the vanilla widgets; the versioned subclass calls it before drawing them. */
    protected void drawBrowser(BrowserCanvas canvas) {
        targets.clear();
        int left = columnLeft();
        int right = left + columnWidth();
        BrowserToolbar.drawTabs(canvas, targets, allServers(), left, right, chipAnchors, this::selectTab);
        int searchRight = BrowserToolbar.drawChips(canvas, targets, right, chipAnchors, this::toggleMenu);
        if (searchBox != null) {
            searchBox.setX(left);
            searchBox.setWidth(Math.max(40, searchRight - left - 3));
        }
        int contentTop = BrowserToolbar.TOOL_TOP + BrowserToolbar.TOOL_HEIGHT + 5;
        int contentBottom = height - FOOTER_HEIGHT - 3;
        listView.setBounds(left, contentTop, right, contentBottom);
        listView.draw(canvas, shown, selected, icons, emptyListText());
    }

    /** Menus and tooltips go above the vanilla widgets; the versioned subclass calls it after drawing them. */
    protected void drawOverlays(BrowserCanvas canvas) {
        drawnMenu = null;
        if (openMenu != null) {
            Integer anchor = chipAnchors.get(openMenu);
            drawnMenu = BrowserToolbar.menu(openMenu, anchor == null ? MARGIN : anchor, allServers(), this::filtersChanged);
            drawnMenu.draw(canvas, targets, width, height);
        } else if (rowMenu != null) {
            drawnMenu = rowMenu.build(actions(), this::rearrange);
            drawnMenu.draw(canvas, targets, width, height);
        } else {
            targets.drawTooltip(canvas);
        }
    }

    private String emptyListText() {
        if (!ServerBrowser.search.isBlank()) {
            return "No server matches the search";
        }
        return ServerBrowser.CONFIG.tab == BrowserTab.RECENT ? "You have not joined a server yet" : "No servers in this tab";
    }

    /** A click on the Region tab while it is open picks another region. */
    private void selectTab(BrowserTab tab) {
        if (tab == BrowserTab.REGION && ServerBrowser.CONFIG.tab == BrowserTab.REGION) {
            toggleMenu(BrowserToolbar.ChipMenu.REGION);
            return;
        }
        ServerBrowser.CONFIG.tab = tab;
        ServerBrowser.CONFIG.save();
        listView.scrollToTop();
        rearrange();
    }

    private void toggleMenu(BrowserToolbar.ChipMenu menu) {
        openMenu = openMenu == menu ? null : menu;
    }

    private void filtersChanged() {
        ServerBrowser.CONFIG.save();
        if (drawnMenu != null && drawnMenu.closesOnPick()) {
            openMenu = null;
        }
        listView.scrollToTop();
        rearrange();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (openMenu != null || rowMenu != null) {
            if (drawnMenu != null && drawnMenu.contains(event.x(), event.y())) {
                targets.click(event.x(), event.y());
                if (rowMenu != null && rowMenu.isClosed()) {
                    rowMenu = null;
                }
            } else {
                openMenu = null;
                rowMenu = null;
            }
            return true;
        }
        if (super.mouseClicked(event, doubleClick) || targets.click(event.x(), event.y())) {
            return true;
        }
        if (listView.startScrollbarDrag(event.x(), event.y(), shown.size())) {
            return true;
        }
        ServerData row = listView.rowAt(event.x(), event.y(), shown);
        if (row == null) {
            return false;
        }
        select(row);
        if (event.button() == RIGHT_BUTTON) {
            rowMenu = new ServerRowMenu(row, (int) event.x(), (int) event.y());
        } else if (doubleClick) {
            actions().join(row);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        return listView.dragScrollbar(event.y(), shown.size()) || super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        listView.stopScrollbarDrag();
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (listView.contains(x, y)) {
            listView.scrollBy(-scrollY * ServerListView.rowHeight(), shown.size());
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if ((openMenu != null || rowMenu != null) && event.isEscape()) {
            openMenu = null;
            rowMenu = null;
            return true;
        }
        if (event.isUp() || event.isDown()) {
            moveSelection(event.isDown() ? 1 : -1);
            return true;
        }
        if (event.isConfirmation() && selected != null) {
            actions().join(selected);
            return true;
        }
        boolean searching = searchBox != null && searchBox.isFocused();
        if (!searching && event.isCopy() && selected != null) {
            ServerRowMenu.copyAddress(selected);
            return true;
        }
        return super.keyPressed(event);
    }

    /** Typing anywhere searches: the first letter moves the focus into the search box. */
    @Override
    public boolean charTyped(CharacterEvent event) {
        if (searchBox != null && !searchBox.isFocused() && event.isAllowedChatCharacter()) {
            setFocused(searchBox);
        }
        return super.charTyped(event);
    }

    private void moveSelection(int step) {
        if (shown.isEmpty()) {
            return;
        }
        int index = selected == null ? (step > 0 ? -1 : shown.size()) : shown.indexOf(selected);
        int next = Math.max(0, Math.min(shown.size() - 1, index + step));
        select(shown.get(next));
        listView.ensureVisible(next, shown.size());
    }
}
