package com.pikselblok.pikselagent.session;

import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.gamerules.GameRules;

/** The one place the LevelSettings constructor differs between releases; this is the 1.21.11 copy. */
final class WorldCreationVersionBridge {
    private WorldCreationVersionBridge() {}

    static LevelSettings defaultSettings(String displayName, GameType gameType, boolean allowCommands) {
        return new LevelSettings(
                displayName,
                gameType,
                false,
                Difficulty.NORMAL,
                allowCommands,
                new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures()),
                WorldDataConfiguration.DEFAULT);
    }
}
