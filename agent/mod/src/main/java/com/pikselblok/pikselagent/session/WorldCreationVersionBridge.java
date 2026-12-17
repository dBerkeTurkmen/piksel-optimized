package com.pikselblok.pikselagent.session;

import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;

/** The one place the LevelSettings constructor differs between releases; this is the 26.x copy (1.21.11 has its own). */
final class WorldCreationVersionBridge {
    private WorldCreationVersionBridge() {}

    static LevelSettings defaultSettings(String displayName, GameType gameType, boolean allowCommands) {
        return new LevelSettings(
                displayName, gameType, LevelSettings.DifficultySettings.DEFAULT, allowCommands, WorldDataConfiguration.DEFAULT);
    }
}
