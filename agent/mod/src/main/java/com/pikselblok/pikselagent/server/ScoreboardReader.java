package com.pikselblok.pikselagent.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Comparator;
import java.util.List;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.jspecify.annotations.Nullable;

/** Reads scoreboard display slots with the same ordering, team decoration and number formats the HUD uses. Client thread only. */
final class ScoreboardReader {
    // Same limit and order as the vanilla sidebar: highest score first, ties by name.
    private static final int SIDEBAR_MAXIMUM_LINES = 15;
    private static final int OTHER_SLOT_MAXIMUM_ENTRIES = 10;
    private static final Comparator<PlayerScoreEntry> SIDEBAR_ORDER = Comparator
            .comparingInt(PlayerScoreEntry::value)
            .reversed()
            .thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);

    private ScoreboardReader() {}

    record SidebarLine(String text, int value, String shownValue) {}

    record Sidebar(String objectiveName, String title, List<SidebarLine> lines) {}

    static JsonObject read(Minecraft minecraft) {
        Scoreboard scoreboard = requireWorld(minecraft).getScoreboard();
        JsonObject result = new JsonObject();
        Sidebar sidebar = sidebar(minecraft);
        result.add("sidebar", sidebar == null ? null : describeSidebar(sidebar));
        result.add("list", describeOtherSlot(scoreboard, DisplaySlot.LIST));
        result.add("belowName", describeOtherSlot(scoreboard, DisplaySlot.BELOW_NAME));
        JsonArray objectiveNames = new JsonArray();
        scoreboard.getObjectiveNames().stream().sorted().forEach(objectiveNames::add);
        result.add("objectiveNames", objectiveNames);
        return result;
    }

    static @Nullable Sidebar sidebar(Minecraft minecraft) {
        Scoreboard scoreboard = requireWorld(minecraft).getScoreboard();
        LocalPlayer player = minecraft.player;
        Objective objective = sidebarObjective(scoreboard, player);
        if (objective == null) {
            return null;
        }
        NumberFormat defaultFormat = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        List<SidebarLine> lines = scoreboard.listPlayerScores(objective).stream()
                .filter(entry -> !entry.isHidden())
                .sorted(SIDEBAR_ORDER)
                .limit(SIDEBAR_MAXIMUM_LINES)
                .map(entry -> new SidebarLine(
                        PlainText.strip(PlayerTeam.formatNameForTeam(
                                scoreboard.getPlayersTeam(entry.owner()), entry.ownerName()).getString()),
                        entry.value(),
                        PlainText.strip(entry.formatValue(defaultFormat).getString())))
                .toList();
        return new Sidebar(objective.getName(), PlainText.strip(objective.getDisplayName().getString()), lines);
    }

    private static ClientLevel requireWorld(Minecraft minecraft) {
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            throw new IllegalStateException("not in a world");
        }
        return level;
    }

    // A team colour slot wins over the plain sidebar for members of that team, as in vanilla.
    private static @Nullable Objective sidebarObjective(Scoreboard scoreboard, LocalPlayer player) {
        PlayerTeam team = scoreboard.getPlayersTeam(player.getScoreboardName());
        if (team != null) {
            DisplaySlot teamSlot = GameVersionBridge.teamSidebarSlot(team);
            if (teamSlot != null) {
                Objective teamObjective = scoreboard.getDisplayObjective(teamSlot);
                if (teamObjective != null) {
                    return teamObjective;
                }
            }
        }
        return scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
    }

    private static JsonObject describeSidebar(Sidebar sidebar) {
        JsonArray lines = new JsonArray();
        for (SidebarLine line : sidebar.lines()) {
            JsonObject json = new JsonObject();
            json.addProperty("text", line.text());
            json.addProperty("value", line.value());
            json.addProperty("shownValue", line.shownValue());
            lines.add(json);
        }
        JsonObject json = new JsonObject();
        json.addProperty("objective", sidebar.objectiveName());
        json.addProperty("title", sidebar.title());
        json.add("lines", lines);
        return json;
    }

    private static @Nullable JsonObject describeOtherSlot(Scoreboard scoreboard, DisplaySlot slot) {
        Objective objective = scoreboard.getDisplayObjective(slot);
        if (objective == null) {
            return null;
        }
        JsonArray entries = new JsonArray();
        scoreboard.listPlayerScores(objective).stream()
                .filter(entry -> !entry.isHidden())
                .sorted(SIDEBAR_ORDER)
                .limit(OTHER_SLOT_MAXIMUM_ENTRIES)
                .forEach(entry -> {
                    JsonObject json = new JsonObject();
                    json.addProperty("owner", entry.owner());
                    json.addProperty("value", entry.value());
                    entries.add(json);
                });
        JsonObject json = new JsonObject();
        json.addProperty("objective", objective.getName());
        json.addProperty("title", PlainText.strip(objective.getDisplayName().getString()));
        json.addProperty("renderType", objective.getRenderType().getId());
        json.addProperty("entryCount", scoreboard.listPlayerScores(objective).size());
        json.add("topEntries", entries);
        return json;
    }
}
