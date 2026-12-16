package com.pikselblok.pikseloptimized;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import org.jspecify.annotations.Nullable;

/** The right-click menu of a list row. Every pick closes it except "Region", which turns it into the region list. */
final class ServerRowMenu {
    private final ServerData server;
    private final int left;
    private final int top;
    private boolean picksRegion;
    private boolean closed;

    ServerRowMenu(ServerData server, int left, int top) {
        this.server = server;
        this.left = left;
        this.top = top;
    }

    boolean isClosed() {
        return closed;
    }

    /** Built again every frame like the chip menus, so labels follow the current state. */
    PopupMenu build(ServerListActions actions, Runnable listChanged) {
        List<PopupMenu.Item> items = new ArrayList<>();
        ServerCategory override = ServerBrowser.categoryOverride(server);
        if (picksRegion) {
            String detected = ServerBrowser.facts(server).detectedCategory().label;
            items.add(new PopupMenu.Item("Auto (" + detected + ")", null, override == null,
                    () -> setRegion(null, listChanged)));
            for (ServerCategory region : ServerCategory.values()) {
                items.add(new PopupMenu.Item(region.label, null, region == override, () -> setRegion(region, listChanged)));
            }
            return new PopupMenu(left, top, true, items);
        }
        items.add(closing("Join", () -> actions.join(server)));
        boolean favorite = ServerBrowser.isFavorite(server);
        items.add(closing(favorite ? "★ Remove from favorites" : "☆ Add to favorites", () -> {
            toggleFavorite(server);
            listChanged.run();
        }));
        items.add(closing("Copy address", () -> copyAddress(server)));
        String region = override == null ? "Auto (" + ServerBrowser.categoryOf(server).label + ")" : override.label;
        items.add(new PopupMenu.Item("Region: " + region + " ▸", null, false, () -> picksRegion = true));
        if (!server.isLan()) {
            items.add(closing("Edit", () -> actions.edit(server)));
            items.add(closing("Delete", () -> actions.delete(server)));
        }
        return new PopupMenu(left, top, true, items);
    }

    private PopupMenu.Item closing(String label, Runnable action) {
        return new PopupMenu.Item(label, null, false, () -> {
            closed = true;
            action.run();
        });
    }

    /** null goes back to the detected region. */
    private void setRegion(@Nullable ServerCategory region, Runnable listChanged) {
        closed = true;
        String key = ServerBrowser.key(server);
        if (region == null) {
            ServerBrowser.CONFIG.categoryOverrides.remove(key);
        } else {
            ServerBrowser.CONFIG.categoryOverrides.put(key, region);
        }
        ServerBrowser.CONFIG.save();
        listChanged.run();
    }

    private static void toggleFavorite(ServerData server) {
        String key = ServerBrowser.key(server);
        if (!ServerBrowser.CONFIG.favorites.remove(key)) {
            ServerBrowser.CONFIG.favorites.add(key);
        }
        ServerBrowser.CONFIG.save();
    }

    static void copyAddress(ServerData server) {
        Minecraft.getInstance().keyboardHandler.setClipboard(server.ip);
    }
}
