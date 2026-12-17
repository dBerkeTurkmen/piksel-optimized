package com.pikselblok.pikselagent.construction;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Turns the plan input shared by /build/start and /build/preview into absolute targets. Pure data work (file parsing,
 * registry lookups, state rotation), so it runs on the HTTP worker, not the client thread.
 */
final class BuildPlanLoader {
    private static final int MAX_TARGETS = 1_000_000;

    private BuildPlanLoader() {}

    private record Origin(int x, int y, int z) {}

    static LoadedPlan load(ApiRequest request) {
        boolean hasBlocks = request.has("blocks");
        boolean hasFile = request.has("file");
        if (hasBlocks == hasFile) {
            throw new IllegalArgumentException("give exactly one of blocks or file");
        }
        Origin origin = originFrom(request);
        PlanTransform transform = PlanTransform.of(request.optionalInt("rotation", 0),
                PlanTransform.Mirroring.parse(request.optionalString("mirror", "none")));
        if (origin == null && (hasFile || !transform.isIdentity())) {
            throw new IllegalArgumentException("origin {x,y,z} is required for a file and for rotation or mirror");
        }
        List<Schematic.SchematicBlock> blocks;
        String source;
        if (hasFile) {
            Path path = resolveExisting(request.requiredString("file"));
            Schematic schematic = SchematicFiles.read(path);
            blocks = schematic.blocks();
            source = schematic.format() + " " + path;
        } else {
            blocks = inlineBlocks(request.requiredJson("blocks"));
            source = "inline";
        }
        Origin placement = origin != null ? origin : new Origin(0, 0, 0);
        return convert(source, blocks, placement, transform, request.optionalBoolean("skipAir", true),
                request.optionalBoolean("replace", false), request.optionalBoolean("requireAllMaterials", true));
    }

    private static LoadedPlan convert(String source, List<Schematic.SchematicBlock> blocks, Origin origin,
            PlanTransform transform, boolean skipAir, boolean replace, boolean requireAllMaterials) {
        Map<BlockPos, BuildTarget> targetsByPosition = new LinkedHashMap<>();
        Map<BlockPos, BuildTarget> companionsByPosition = new LinkedHashMap<>();
        Map<String, Integer> problems = new TreeMap<>();
        Map<String, BlockState> parsedStates = new LinkedHashMap<>();
        int skippedAir = 0;
        for (Schematic.SchematicBlock block : blocks) {
            BlockStateText text = BlockStateText.parse(block.state());
            if (text.isAir() && skipAir) {
                skippedAir++;
                continue;
            }
            if (BuildStateRules.isUnplaceable(text)) {
                problems.merge("unplaceable " + text.blockId(), 1, Integer::sum);
                continue;
            }
            BlockState state = parsedStates.get(block.state());
            if (state == null) {
                List<String> ignored = new ArrayList<>();
                try {
                    state = BuildStates.parse(text, ignored);
                } catch (IllegalArgumentException exception) {
                    problems.merge(exception.getMessage(), 1, Integer::sum);
                    continue;
                }
                ignored.forEach(property -> problems.merge("ignored property " + property, 1, Integer::sum));
                parsedStates.put(block.state(), state);
            }
            BlockState placed = BuildStates.transform(state, transform);
            BlockStateText placedText = BuildStates.text(placed);
            BlockPos position = new BlockPos(origin.x() + transform.x(block.x(), block.z()), origin.y() + block.y(),
                    origin.z() + transform.z(block.x(), block.z()));
            Item item = placed.getBlock().asItem();
            if (!text.isAir() && item == Items.AIR) {
                problems.merge("no item places " + placedText.blockId(), 1, Integer::sum);
                continue;
            }
            BuildTarget target = new BuildTarget(position, placed, placedText, item, BuildStates.itemId(item),
                    BuildStates.kindOf(placed, placedText));
            if (BuildStateRules.isPlacedWithItsOtherPart(placedText)) {
                companionsByPosition.put(position, target);
            } else {
                targetsByPosition.put(position, target);
            }
            if (targetsByPosition.size() > MAX_TARGETS) {
                throw new IllegalArgumentException("plan has more than " + MAX_TARGETS + " blocks");
            }
        }
        List<BuildTarget> targets = new ArrayList<>(targetsByPosition.values());
        List<BuildTarget> companions = new ArrayList<>(companionsByPosition.values());
        if (targets.isEmpty()) {
            throw new IllegalArgumentException("plan has nothing to place" + (problems.isEmpty() ? "" : ": " + problems));
        }
        BlockPos min = targets.getFirst().position;
        BlockPos max = min;
        for (BuildTarget target : targets) {
            min = BlockPos.min(min, target.position);
            max = BlockPos.max(max, target.position);
        }
        return new LoadedPlan(source, targets, companions, min, max, skippedAir, problems, replace,
                requireAllMaterials);
    }

    private static @Nullable Origin originFrom(ApiRequest request) {
        if (!request.has("origin")) {
            return null;
        }
        JsonObject origin = request.requiredJson("origin").getAsJsonObject();
        return new Origin(requiredInt(origin, "x", "origin"), requiredInt(origin, "y", "origin"),
                requiredInt(origin, "z", "origin"));
    }

    private static List<Schematic.SchematicBlock> inlineBlocks(JsonElement json) {
        JsonArray array = json.getAsJsonArray();
        List<Schematic.SchematicBlock> blocks = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            JsonObject entry = array.get(index).getAsJsonObject();
            String where = "blocks[" + index + "]";
            if (!entry.has("block")) {
                throw new IllegalArgumentException(where + " is missing block");
            }
            blocks.add(new Schematic.SchematicBlock(requiredInt(entry, "x", where), requiredInt(entry, "y", where),
                    requiredInt(entry, "z", where), entry.get("block").getAsString()));
        }
        return blocks;
    }

    private static int requiredInt(JsonObject object, String name, String where) {
        if (!object.has(name) || object.get(name).isJsonNull()) {
            throw new IllegalArgumentException(where + " is missing " + name);
        }
        return object.get(name).getAsInt();
    }

    /** Relative paths are looked up in .minecraft/schematics first, then .minecraft. */
    static Path resolveExisting(String file) {
        Path path = Path.of(file);
        if (path.isAbsolute()) {
            if (!Files.isRegularFile(path)) {
                throw new IllegalArgumentException("no such file " + path);
            }
            return path;
        }
        Path gameDirectory = FabricLoader.getInstance().getGameDir();
        for (Path directory : List.of(gameDirectory.resolve("schematics"), gameDirectory)) {
            Path candidate = directory.resolve(file);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("no such file " + file + " in " + gameDirectory.resolve("schematics")
                + " or " + gameDirectory);
    }

    /** Where /build/capture writes: relative paths go to .minecraft/schematics, ".schem" is added when missing. */
    static Path resolveForWriting(String file) {
        String withExtension = file.toLowerCase(java.util.Locale.ROOT).endsWith(".schem") ? file : file + ".schem";
        Path path = Path.of(withExtension);
        return path.isAbsolute() ? path : FabricLoader.getInstance().getGameDir().resolve("schematics").resolve(path);
    }
}
