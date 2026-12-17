package com.pikselblok.pikselagent.session;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.AgentClientMod;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelStorageException;
import net.minecraft.world.level.storage.LevelSummary;
import org.jspecify.annotations.Nullable;

/** Lists, opens and creates singleplayer saves with the same calls the world selection screens make. */
final class SingleplayerWorlds {
    private static final long SUMMARY_TIMEOUT_SECONDS = 20;
    private static final String FALLBACK_FOLDER_NAME = "World";

    private SingleplayerWorlds() {}

    /** Reads the save folder; call from a non-client thread (the summaries load on a background executor). */
    static List<LevelSummary> listSummaries(Minecraft minecraft) {
        try {
            List<LevelSummary> summaries = minecraft.getLevelSource()
                    .loadLevelSummaries(minecraft.getLevelSource().findLevelCandidates())
                    .get(SUMMARY_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return summaries.stream().sorted(Comparator.comparingLong(LevelSummary::getLastPlayed).reversed()).toList();
        } catch (LevelStorageException | ExecutionException | TimeoutException exception) {
            throw new IllegalStateException("could not read the saves folder: " + exception, exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while reading the saves folder", exception);
        }
    }

    static JsonArray describe(List<LevelSummary> summaries) {
        JsonArray worlds = new JsonArray();
        for (LevelSummary summary : summaries) {
            JsonObject world = new JsonObject();
            world.addProperty("folder", summary.getLevelId());
            world.addProperty("name", summary.getLevelName());
            world.addProperty("lastPlayedEpochMillis", summary.getLastPlayed());
            world.addProperty("gameMode", summary.getGameMode().getName());
            world.addProperty("hardcore", summary.isHardcore());
            world.addProperty("cheats", summary.hasCommands());
            world.addProperty("version", summary.getWorldVersionName().getString());
            world.addProperty("openable", !summary.isDisabled());
            world.addProperty("locked", summary.isLocked());
            worlds.add(world);
        }
        return worlds;
    }

    /** Matches the folder name exactly, else a display name that is unique. */
    static LevelSummary find(List<LevelSummary> summaries, String name) {
        LevelSummary byDisplayName = null;
        int displayNameMatches = 0;
        for (LevelSummary summary : summaries) {
            if (summary.getLevelId().equals(name)) {
                return summary;
            }
            if (summary.getLevelName().equals(name)) {
                byDisplayName = summary;
                displayNameMatches++;
            }
        }
        if (displayNameMatches == 1 && byDisplayName != null) {
            return byDisplayName;
        }
        throw new IllegalArgumentException(displayNameMatches > 1
                ? "several worlds are named " + name + "; use the folder name from /world/list"
                : "no world with folder or name " + name + "; see /world/list");
    }

    /** Client thread. */
    static String scheduleOpen(Minecraft minecraft, LevelSummary summary) {
        requireTitleState(minecraft);
        if (summary.isDisabled()) {
            throw new IllegalArgumentException("world " + summary.getLevelId() + " cannot be opened: "
                    + summary.getInfo().getString());
        }
        String folder = summary.getLevelId();
        minecraft.execute(() -> minecraft.createWorldOpenFlows().openWorld(folder, () -> { }));
        return "opening " + folder + "; a confirmation screen (experimental, backup) may appear first, see /state."
                + " Poll /state until connected is true";
    }

    /** Client thread. */
    static String scheduleCreate(Minecraft minecraft, String displayName, GameType gameType, @Nullable String seedText) {
        requireTitleState(minecraft);
        OptionalLong seed = seedText == null || seedText.isBlank() ? OptionalLong.empty() : WorldOptions.parseSeed(seedText);
        WorldOptions options = new WorldOptions(seed.orElseGet(WorldOptions::randomSeed), true, false);
        Path savesFolder = minecraft.getLevelSource().getBaseDir();
        String folder = freeFolderName(savesFolder, displayName);
        Screen parent = GameVersionBridge.currentScreen(minecraft);
        minecraft.execute(() -> {
            try {
                minecraft.createWorldOpenFlows().createFreshLevel(
                        folder,
                        WorldCreationVersionBridge.defaultSettings(displayName, gameType, true),
                        options,
                        WorldPresets::createNormalWorldDimensions,
                        parent);
            } catch (RuntimeException exception) {
                AgentClientMod.LOGGER.error("creating world {} failed", folder, exception);
            }
        });
        return "creating world " + folder + " (" + gameType.getName() + ", default settings, cheats on); poll /state"
                + " until connected is true";
    }

    static String freeFolderName(Path savesFolder, String displayName) {
        String cleaned = displayName.replaceAll("[\\\\/:*?\"<>|]", "_").strip();
        String base = cleaned.isEmpty() || cleaned.equals(".") || cleaned.equals("..") ? FALLBACK_FOLDER_NAME : cleaned;
        String candidate = base;
        for (int suffix = 2; Files.exists(savesFolder.resolve(candidate)); suffix++) {
            candidate = base + " (" + suffix + ")";
        }
        return candidate;
    }

    private static void requireTitleState(Minecraft minecraft) {
        if (minecraft.level != null || minecraft.getConnection() != null) {
            throw new IllegalStateException("leave the current world or server first (/disconnect)");
        }
    }
}
