package com.pikselblok.pikselagent.construction;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

public final class BuildRoutes {
    private static final String PLAN_INPUT = " Plan input: either blocks (inline list of {x,y,z,block}, block a state"
            + " string like \"minecraft:oak_stairs[facing=east,half=bottom]\"; unset properties take the block's"
            + " defaults; coordinates absolute, or relative to origin when origin is given) or file (a Sponge .schem v2/v3,"
            + " Litematica .litematic or vanilla structure .nbt; a relative path is looked up in .minecraft/schematics,"
            + " then .minecraft; the file's minimum corner goes to origin, which is then required). rotation (0/90/180/270,"
            + " clockwise seen from above) and mirror (none/left_right = flip north-south, front_back = flip east-west)"
            + " turn the plan around origin, block states included, mirror first. Door tops and bed heads are placed by"
            + " the game with their lower part. Air cells are skipped unless skipAir is false (they then mean"
            + " \"clear this cell\", which needs replace).";

    private BuildRoutes() {}

    public static void register(RouteTable table) {
        BuildController controller = new BuildController(new BuildWalker(table));
        ClientTickEvents.END_CLIENT_TICK.register(controller::onEndClientTick);
        Minecraft minecraft = Minecraft.getInstance();

        table.register("/build/preview",
                "Check a build plan without moving. Returns blockCount, size and min/max corners, alreadyCorrect,"
                        + " occupiedByOtherBlocks, inUnloadedChunks, materials (item, needed, inInventory, missing;"
                        + " nothing is missing in creative), missingItemTotal, firstSteps (the first 10 placements in"
                        + " build order) and planProblems (unknown blocks, ignored properties, unplaceable blocks such"
                        + " as water or fire, with counts)." + PLAN_INPUT,
                planSchema().build(),
                true,
                request -> {
                    LoadedPlan plan = BuildPlanLoader.load(request);
                    return ClientThread.call(() -> BuildPreview.of(minecraft, plan));
                });
        table.register("/build/start",
                "Build a plan block by block like a player, without Litematica or Baritone: bottom-up layers, each"
                        + " block clicked against an existing neighbour with the face, hit point, look direction and"
                        + " sneak that give its exact state (stairs, slabs, logs, doors, beds, torches, buttons,"
                        + " signs, ...), then checked; a wrong block is broken and placed once more. Walks with /goto"
                        + " (ground moves only, never stands in a plan cell, no scaffolding: cells out of reach from"
                        + " any free spot fail). Takes items from the hotbar or inventory; in creative it creates any"
                        + " missing item. In survival it stops in state missing_materials with the list when items"
                        + " are missing (at start unless requireAllMaterials is false, or when an item runs out)."
                        + " Returns at once; poll /build/status. One build at a time: a new start cancels the old one."
                        + " Pauses while a screen is open. Lands first if flying." + PLAN_INPUT,
                planSchema()
                        .bool("replace", "Break blocks that are in the way of the plan (default false: such cells"
                                + " are skipped and reported)", false)
                        .bool("requireAllMaterials", "Survival: refuse to start until every item is in the"
                                + " inventory (default true); false builds until something runs out", false)
                        .build(),
                false,
                request -> {
                    LoadedPlan plan = BuildPlanLoader.load(request);
                    return ClientThread.call(() -> controller.start(minecraft, plan));
                });
        table.register("/build/status",
                "Progress of a build job (default: the active one, else the latest; the last 8 are kept). Fields:"
                        + " id, state (running/paused/missing_materials/finished/failed/cancelled, or none), reason,"
                        + " total, placed, alreadyCorrect, remaining, failed, skipped, etaSeconds, elapsedMs,"
                        + " currentStep (phase select/walk/aim/click/verify/break, target, walkingTo), screenOpen,"
                        + " missingMaterials, errorCount and errors (last 20: x, y, z, block, status, reason),"
                        + " lastWalkProblem, planProblems, and after the end finalCheck (cells whose full state differs,"
                        + " usually neighbour-driven properties like stair shape).",
                JsonSchema.object().string("id", "Job id from /build/start, e.g. \"build-2\" (optional)", false).build(),
                true,
                request -> {
                    String jobId = request.has("id") ? request.requiredString("id") : null;
                    return ClientThread.call(() -> controller.status(jobId));
                });
        table.register("/build/pause",
                "Pause the running build: stops walking, releases keys, keeps progress. Returns the status.",
                JsonSchema.empty(), false, request -> ClientThread.call(() -> controller.pause(minecraft)));
        table.register("/build/resume",
                "Continue a paused build, or one waiting in missing_materials once the items are in the inventory"
                        + " (it re-checks and stays waiting, listing what is still missing). Returns the status.",
                JsonSchema.empty(), false, request -> ClientThread.call(() -> controller.resume(minecraft)));
        table.register("/build/cancel",
                "Stop the active build for good (placed blocks stay). Returns the status.",
                JsonSchema.empty(), false, request -> ClientThread.call(() -> controller.cancel(minecraft)));
        table.register("/build/capture",
                "Save a box of blocks the client has loaded to a Sponge v3 .schem file, to copy a build and later"
                        + " /build/start it elsewhere. Block states only: chest contents, sign text and entities are"
                        + " not saved. At most 2,000,000 cells; every chunk of the box must be loaded. A relative file"
                        + " goes to .minecraft/schematics; .schem is added when missing. Returns file, width, height,"
                        + " length and nonAirBlocks.",
                JsonSchema.object()
                        .anyObject("from", "One corner {x,y,z} (inclusive)", true)
                        .anyObject("to", "Opposite corner {x,y,z} (inclusive)", true)
                        .string("file", "Output path, e.g. \"my_house\" or an absolute path", true)
                        .bool("overwrite", "Replace an existing file (default false)", false)
                        .build(),
                false,
                request -> capture(minecraft, request));
    }

    private static JsonSchema planSchema() {
        return JsonSchema.object()
                .array("blocks", "object", "Inline plan: [{\"x\":0,\"y\":0,\"z\":0,\"block\":\"minecraft:oak_planks\"}, ...]",
                        false)
                .string("file", "Schematic file (.schem, .litematic, .nbt)", false)
                .anyObject("origin", "{x,y,z}: where plan 0,0,0 goes (required for file, rotation or mirror)", false)
                .integer("rotation", "0, 90, 180 or 270 degrees clockwise around origin (default 0)", false)
                .stringEnum("mirror", "Mirror before rotating (default none)", false, "none", "left_right",
                        "front_back")
                .bool("skipAir", "Ignore air cells of the plan (default true)", false);
    }

    private static JsonObject capture(Minecraft minecraft, ApiRequest request) {
        BlockPos from = position(request.requiredJson("from").getAsJsonObject(), "from");
        BlockPos to = position(request.requiredJson("to").getAsJsonObject(), "to");
        Path file = BuildPlanLoader.resolveForWriting(request.requiredString("file"));
        boolean overwrite = request.optionalBoolean("overwrite", false);
        if (Files.exists(file) && !overwrite) {
            throw new IllegalArgumentException(file + " exists; pass overwrite:true to replace it");
        }
        RegionCapture.Captured captured = ClientThread.call(() -> {
            ClientLevel level = minecraft.level;
            if (level == null) {
                throw new IllegalStateException("not in a world");
            }
            return RegionCapture.capture(level, from, to);
        });
        try {
            @Nullable Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(file, captured.fileBytes());
        } catch (IOException exception) {
            throw new IllegalStateException("could not write " + file + ": " + exception.getMessage(), exception);
        }
        JsonObject result = new JsonObject();
        result.addProperty("file", file.toString());
        result.addProperty("width", captured.width());
        result.addProperty("height", captured.height());
        result.addProperty("length", captured.length());
        result.addProperty("nonAirBlocks", captured.nonAirBlocks());
        return result;
    }

    private static BlockPos position(JsonObject json, String name) {
        for (String axis : new String[] {"x", "y", "z"}) {
            if (!json.has(axis)) {
                throw new IllegalArgumentException(name + " is missing " + axis);
            }
        }
        return new BlockPos((int) Math.floor(json.get("x").getAsDouble()), (int) Math.floor(json.get("y").getAsDouble()),
                (int) Math.floor(json.get("z").getAsDouble()));
    }
}
