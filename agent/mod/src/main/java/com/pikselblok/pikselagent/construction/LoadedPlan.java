package com.pikselblok.pikselagent.construction;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;

/**
 * A plan turned into absolute targets, in no particular order yet. {@code problems} counts what was left out and why
 * (unknown blocks, ignored properties, unplaceable blocks); {@code companionCells} are door tops and bed heads the game
 * places itself, verified but never clicked.
 */
record LoadedPlan(String source, List<BuildTarget> targets, List<BuildTarget> companionCells, BlockPos min,
        BlockPos max, int skippedAir, Map<String, Integer> problems, boolean replace, boolean requireAllMaterials) {
    LoadedPlan {
        targets = List.copyOf(targets);
        companionCells = List.copyOf(companionCells);
        problems = Map.copyOf(problems);
    }

    StandSpotRanking.Footprint footprint() {
        return new StandSpotRanking.Footprint(min.getX(), min.getZ(), max.getX(), max.getZ());
    }
}
