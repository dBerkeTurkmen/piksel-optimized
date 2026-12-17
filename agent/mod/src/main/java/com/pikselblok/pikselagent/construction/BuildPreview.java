package com.pikselblok.pikselagent.construction;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

/** /build/preview: what a plan would need and do, with no movement. Client thread only. */
final class BuildPreview {
    private static final int LISTED_STEPS = 10;

    private BuildPreview() {}

    static JsonObject of(Minecraft minecraft, LoadedPlan plan) {
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            throw new IllegalStateException("not in a world");
        }
        List<BuildTarget> order = BuildWorldChecks.buildOrder(level, plan.targets());
        int alreadyCorrect = 0;
        int occupied = 0;
        int unloaded = 0;
        for (BuildTarget target : order) {
            switch (BuildWorldChecks.readiness(level, target, false)) {
                case COMPLETE -> alreadyCorrect++;
                case OCCUPIED -> occupied++;
                default -> {
                    if (!level.isLoaded(target.position)) {
                        unloaded++;
                    }
                }
            }
        }
        boolean infinite = BuildInventory.hasInfiniteMaterials(player);
        List<MaterialTally.Line> materials = MaterialTally.tally(BuildWorldChecks.itemsStillNeeded(level, order),
                BuildInventory.counts(player), infinite);

        JsonObject json = new JsonObject();
        json.addProperty("source", plan.source());
        json.addProperty("blockCount", order.size());
        json.addProperty("placedByTheGame", plan.companionCells().size());
        json.addProperty("skippedAir", plan.skippedAir());
        json.add("min", position(plan.min()));
        json.add("max", position(plan.max()));
        JsonObject size = new JsonObject();
        size.addProperty("x", plan.max().getX() - plan.min().getX() + 1);
        size.addProperty("y", plan.max().getY() - plan.min().getY() + 1);
        size.addProperty("z", plan.max().getZ() - plan.min().getZ() + 1);
        json.add("size", size);
        json.addProperty("alreadyCorrect", alreadyCorrect);
        json.addProperty("occupiedByOtherBlocks", occupied);
        json.addProperty("inUnloadedChunks", unloaded);
        json.addProperty("creative", infinite);
        json.add("materials", BuildJson.materials(materials));
        json.addProperty("missingItemTotal", materials.stream().mapToInt(MaterialTally.Line::missing).sum());
        JsonArray steps = new JsonArray();
        for (BuildTarget target : order) {
            if (steps.size() >= LISTED_STEPS) {
                break;
            }
            JsonObject step = target.toJson();
            step.addProperty("action", target.text.isAir() ? "clear" : "place");
            steps.add(step);
        }
        json.add("firstSteps", steps);
        if (!plan.problems().isEmpty()) {
            JsonObject problems = new JsonObject();
            for (Map.Entry<String, Integer> problem : plan.problems().entrySet()) {
                problems.addProperty(problem.getKey(), problem.getValue());
            }
            json.add("planProblems", problems);
        }
        return json;
    }

    private static JsonObject position(BlockPos position) {
        JsonObject json = new JsonObject();
        json.addProperty("x", position.getX());
        json.addProperty("y", position.getY());
        json.addProperty("z", position.getZ());
        return json;
    }
}
