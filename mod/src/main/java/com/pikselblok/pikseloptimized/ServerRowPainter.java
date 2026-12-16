package com.pikselblok.pikseloptimized;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** One list row: icon, name with tags, players and ping on the right, then the MOTD (two lines, or one when compact). */
final class ServerRowPainter {
    private static final int GAP = 4;

    private ServerRowPainter() {}

    static void draw(BrowserCanvas canvas, ServerData server, ServerIcons icons, int left, int top, int right,
            int rowHeight, boolean hovered) {
        Font font = Minecraft.getInstance().font;
        boolean compact = ServerBrowser.CONFIG.compactRows;
        int iconSize = compact ? 18 : 32;
        canvas.icon(icons.texture(server), left, top + 2, iconSize);
        int textLeft = left + iconSize + GAP;
        int lineTop = top + 2;

        int statusLeft = drawStatus(canvas, font, server, right, lineTop, hovered);
        ServerFacts facts = ServerBrowser.facts(server);
        String tags = tags(server, facts);
        int nameRoom = Math.max(0, statusLeft - GAP - textLeft - (tags.isEmpty() ? 0 : font.width(tags) + GAP));
        String name = font.plainSubstrByWidth(ServerBrowser.displayName(server), nameRoom);
        boolean offline = server.state() == ServerData.State.UNREACHABLE;
        canvas.text(name, textLeft, lineTop, offline ? BrowserColors.TEXT_DIM : BrowserColors.TEXT);
        if (!tags.isEmpty()) {
            canvas.text(tags, textLeft + font.width(name) + GAP, lineTop, facts.warning() != null ? BrowserColors.BAD : BrowserColors.WARN);
        }

        List<FormattedCharSequence> motd = ServerListView.motdLines(server, right - textLeft);
        int motdLines = compact ? 1 : 2;
        for (int line = 0; line < Math.min(motdLines, motd.size()); line++) {
            canvas.text(motd.get(line), textLeft, lineTop + 10 + line * 10, offline ? BrowserColors.TEXT_FAINT : BrowserColors.TEXT_DIM);
        }
        boolean overNameLine = hovered && canvas.mouseX() < statusLeft && canvas.mouseY() >= lineTop && canvas.mouseY() < lineTop + 9;
        if (overNameLine) {
            canvas.tooltip(nameTooltip(font, server, facts), canvas.mouseX(), canvas.mouseY());
        }
    }

    /** The details that do not fit in a row: trust warning, address, version and whether this client can join. */
    private static List<FormattedCharSequence> nameTooltip(Font font, ServerData server, ServerFacts facts) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (facts.warning() != null) {
            lines.addAll(font.split(Component.literal("⚠ " + facts.warning()), 220));
        }
        lines.add(Component.literal(server.ip).getVisualOrderText());
        if (server.state() == ServerData.State.SUCCESSFUL || server.state() == ServerData.State.INCOMPATIBLE) {
            lines.add(Component.literal("Version: ").append(server.version).getVisualOrderText());
            lines.add(Component.literal(ServerBrowser.isJoinable(server) ? "✓ Joinable" : "✗ Not joinable with this version")
                    .getVisualOrderText());
        }
        return lines;
    }

    private static String tags(ServerData server, ServerFacts facts) {
        List<String> tags = new ArrayList<>();
        if (facts.warning() != null) {
            tags.add("⚠");
        }
        boolean answered = server.state() == ServerData.State.SUCCESSFUL || server.state() == ServerData.State.INCOMPATIBLE;
        if (answered && !ServerBrowser.isJoinable(server)) {
            tags.add("✗");
        }
        if (ServerBrowser.isFavorite(server)) {
            tags.add("★");
        }
        ServerCategory region = ServerBrowser.categoryOf(server);
        boolean regionIsObvious = ServerBrowser.CONFIG.tab == BrowserTab.REGION && region == ServerBrowser.CONFIG.region;
        if (!region.code.isEmpty() && !regionIsObvious) {
            tags.add(region.code);
        }
        return String.join(" ", tags);
    }

    /** Draws players and ping right-aligned and returns where they start. */
    private static int drawStatus(BrowserCanvas canvas, Font font, ServerData server, int right, int y, boolean hovered) {
        ServerData.State state = server.state();
        if (state == ServerData.State.UNREACHABLE) {
            String text = "Offline";
            canvas.text(text, right - font.width(text), y, BrowserColors.BAD);
            return right - font.width(text);
        }
        if (state == ServerData.State.INITIAL || state == ServerData.State.PINGING) {
            String text = "…";
            canvas.text(text, right - font.width(text), y, BrowserColors.TEXT_DIM);
            return right - font.width(text);
        }
        String ping = server.ping + "ms";
        int x = right - font.width(ping);
        canvas.text(ping, x, y, BrowserColors.ping(server.ping));
        int online = ServerBrowser.onlinePlayers(server);
        String players = online < 0
                ? "?"
                : PlayerCountFormat.compact(online) + "/" + PlayerCountFormat.compact(server.players == null ? 0 : server.players.max());
        x -= font.width(players) + GAP;
        int playersLeft = x;
        canvas.text(players, x, y, online < 0 ? BrowserColors.TEXT_FAINT : BrowserColors.TEXT);
        int delta = ServerBrowser.lastDelta(server);
        if (delta != 0 && online >= 0) {
            String arrow = (delta > 0 ? "▲" : "▼") + Math.abs(delta);
            x -= font.width(arrow) + 2;
            canvas.text(arrow, x, y, delta > 0 ? BrowserColors.GOOD : BrowserColors.BAD);
        }
        boolean overPlayers = hovered && canvas.mouseX() >= playersLeft && canvas.mouseX() < right
                && canvas.mouseY() >= y && canvas.mouseY() < y + 9;
        if (overPlayers && !server.playerList.isEmpty()) {
            List<FormattedCharSequence> lines = new ArrayList<>();
            for (Component player : server.playerList) {
                lines.add(player.getVisualOrderText());
            }
            canvas.tooltip(lines, canvas.mouseX(), canvas.mouseY());
        }
        return x;
    }
}
