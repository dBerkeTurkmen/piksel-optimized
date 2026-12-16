package com.pikselblok.pikselagent.world;

import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.util.Arrays;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

public final class WorldRoutes {
    private static final int DEFAULT_ENTITY_RADIUS = 32;
    private static final int MAX_ENTITY_RADIUS = 128;
    private static final int DEFAULT_ENTITY_LIMIT = 50;
    private static final int MAX_ENTITY_LIMIT = 500;
    private static final int DEFAULT_BLOCK_RADIUS = 32;
    private static final int MAX_BLOCK_RADIUS = 64;
    private static final int DEFAULT_BLOCK_LIMIT = 50;
    private static final int MAX_BLOCK_LIMIT = 500;
    private static final int DEFAULT_SIGN_RADIUS = 32;
    private static final int MAX_SIGN_RADIUS = 128;
    private static final int DEFAULT_SIGN_LIMIT = 50;
    private static final int MAX_SIGN_LIMIT = 500;
    private static final double MAX_TARGET_REACH = 128;

    private WorldRoutes() {}

    public static void register(RouteTable table) {
        Minecraft minecraft = Minecraft.getInstance();
        table.register("/world/target",
                "What the crosshair points at: type block (id, position, face, block state properties, sign text if"
                        + " it is a sign), entity (type, name, id, health, distance, held items for players) or miss."
                        + " Without reach this is the game's own pick (survival reach, what the player sees). With"
                        + " reach (blocks, up to 128) the view ray is cast that far, ignoring fluids and spectators.",
                JsonSchema.object()
                        .number("reach", "Ray length in blocks, 0 < reach <= 128; omit for the game's own pick", false)
                        .build(),
                true,
                request -> {
                    double reach = request.optionalDouble("reach", 0);
                    if (reach < 0 || reach > MAX_TARGET_REACH) {
                        throw new IllegalArgumentException("reach must be between 0 and " + MAX_TARGET_REACH);
                    }
                    return ClientThread.call(() -> TargetReader.read(minecraft, reach));
                });
        table.register("/world/block",
                "Block id and state properties at integer block coordinates, plus sign text for signs. Fails when the"
                        + " chunk is not loaded on the client or the position is outside the build height.",
                JsonSchema.object()
                        .integer("x", "Block X", true)
                        .integer("y", "Block Y", true)
                        .integer("z", "Block Z", true)
                        .build(),
                true,
                request -> ClientThread.call(() -> {
                    Level level = WorldAccess.requireLevel(minecraft);
                    BlockPos position = new BlockPos(
                            request.requiredInt("x"), request.requiredInt("y"), request.requiredInt("z"));
                    if (level.isOutsideBuildHeight(position)) {
                        throw new IllegalArgumentException("y " + position.getY() + " is outside the build height "
                                + level.getMinY() + ".." + level.getMaxY());
                    }
                    if (!level.isLoaded(position)) {
                        throw new IllegalStateException("chunk of " + position.toShortString() + " is not loaded");
                    }
                    return BlockJson.at(level, position);
                }));
        table.register("/world/use_on_block",
                "Right-click a block face with the main hand, like the use key: opens a crafting table, furnace or"
                        + " chest, presses a button, or places the held block against that face. The player turns to"
                        + " the face first. With item, that item is selected first (moved into the hotbar if needed)."
                        + " The block must be within reach. Returns result, consumed, and the clicked and adjacent"
                        + " blocks as the client sees them right after.",
                JsonSchema.object()
                        .integer("x", "Block X", true)
                        .integer("y", "Block Y", true)
                        .integer("z", "Block Z", true)
                        .stringEnum("face", "Face to click (default: the face turned towards the player)", false,
                                "up", "down", "north", "south", "east", "west")
                        .string("item", "Item id to hold while clicking, e.g. crafting_table", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> BlockInteraction.useOnBlock(
                        minecraft,
                        new BlockPos(request.requiredInt("x"), request.requiredInt("y"), request.requiredInt("z")),
                        request.has("face") ? Direction.byName(request.requiredString("face")) : null,
                        request.has("item") ? request.requiredString("item") : null)));
        table.register("/world/place_block",
                "Place a block item from the inventory against a solid block face. Without x/y/z the nearest free"
                        + " spot in reach (up to 3 blocks out, 3 down, 2 up; air, not inside the player) is used,"
                        + " placed against the block below it when solid, else a wall or ceiling. Returns placedAt"
                        + " with the block now there.",
                JsonSchema.object()
                        .string("item", "Block item id, e.g. crafting_table, furnace, torch", true)
                        .integer("x", "Target X (needs y and z)", false)
                        .integer("y", "Target Y", false)
                        .integer("z", "Target Z", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> BlockInteraction.placeBlock(
                        minecraft,
                        request.requiredString("item"),
                        request.has("x")
                                ? new BlockPos(request.requiredInt("x"), request.requiredInt("y"),
                                        request.requiredInt("z"))
                                : null)));
        table.register("/world/attack_entity",
                "Hit the nearest matching entity within reach, like the attack key on it: the player turns to it"
                        + " first, and by default waits for the attack cooldown so the hit does full damage. Pick it by"
                        + " id (from /world/entities), types (same filter as /world/entities, e.g. zombie, hostile,"
                        + " sheep) and/or a name substring. Fails with the nearest match's distance when it is out of"
                        + " reach. Call it repeatedly to keep fighting.",
                entitySelectorSchema()
                        .bool("waitForCooldown", "Wait up to 1.5 s for full attack strength (default true)", false)
                        .build(),
                false,
                request -> EntityInteraction.attack(
                        minecraft, entitySelector(request), request.optionalBoolean("waitForCooldown", true)));
        table.register("/world/interact_entity",
                "Right-click the nearest matching entity within reach with the main hand, like the use key on it:"
                        + " talks to server NPCs (mode selectors, shops, quests), trades with villagers, shears or"
                        + " feeds animals, mounts horses. Pick it by id, types and/or a name substring (NPC names and"
                        + " holograms often say what they do). Returns the target and the interaction result.",
                entitySelectorSchema().build(),
                false,
                request -> ClientThread.call(() -> EntityInteraction.interact(minecraft, entitySelector(request))));
        table.register("/world/entities",
                "Entities near the player from the client level (only what the server has sent, usually within the"
                        + " server's entity view distance), nearest first, excluding the player. Fields: id, uuid,"
                        + " type, name, customName, position, distance, health/maxHealth for living entities, held"
                        + " items and armor for players, the stack for item entities.",
                JsonSchema.object()
                        .number("radius", "Search radius in blocks (default 32, max 128)", false)
                        .string("types", "Comma-separated filter: players, hostile, items, and/or entity type ids such"
                                + " as zombie or minecraft:villager. Omit for all entities.", false)
                        .integer("limit", "Maximum entities returned (default 50, max 500)", false)
                        .build(),
                true,
                request -> {
                    double radius = request.optionalDouble("radius", DEFAULT_ENTITY_RADIUS);
                    if (radius <= 0 || radius > MAX_ENTITY_RADIUS) {
                        throw new IllegalArgumentException("radius must be above 0 and at most " + MAX_ENTITY_RADIUS);
                    }
                    int limit = boundedLimit(request.optionalInt("limit", DEFAULT_ENTITY_LIMIT), MAX_ENTITY_LIMIT);
                    EntityFilter filter = EntityFilter.parse(request.optionalString("types", ""));
                    return ClientThread.call(() -> EntityScanner.scan(minecraft, radius, filter, limit));
                });
        table.register("/world/find_blocks",
                "Search the chunks the client has loaded around the player for blocks of the given ids, nearest"
                        + " first. Chunks beyond the server's view distance are not loaded and not searched"
                        + " (chunksNotLoaded counts them). Runs on the game thread, so the radius is capped at 64.",
                JsonSchema.object()
                        .string("blocks", "Comma-separated block ids, e.g. \"diamond_ore,minecraft:deepslate_diamond_ore\"",
                                true)
                        .integer("radius", "Search radius in blocks (default 32, max 64)", false)
                        .integer("limit", "Maximum blocks returned (default 50, max 500)", false)
                        .build(),
                true,
                request -> {
                    int radius = request.optionalInt("radius", DEFAULT_BLOCK_RADIUS);
                    if (radius < 1 || radius > MAX_BLOCK_RADIUS) {
                        throw new IllegalArgumentException("radius must be between 1 and " + MAX_BLOCK_RADIUS);
                    }
                    int limit = boundedLimit(request.optionalInt("limit", DEFAULT_BLOCK_LIMIT), MAX_BLOCK_LIMIT);
                    Set<Block> blocks = BlockFinder.resolveBlocks(Arrays.asList(request.requiredString("blocks").split(",")));
                    return ClientThread.call(() -> BlockFinder.find(minecraft, blocks, radius, limit));
                });
        table.register("/world/signs",
                "Sign and hanging sign texts (front and back lines, color, glowing, waxed) within a radius around the"
                        + " player, nearest first, from the block entities of loaded chunks.",
                JsonSchema.object()
                        .integer("radius", "Search radius in blocks (default 32, max 128)", false)
                        .integer("limit", "Maximum signs returned (default 50, max 500)", false)
                        .build(),
                true,
                request -> {
                    int radius = request.optionalInt("radius", DEFAULT_SIGN_RADIUS);
                    if (radius < 1 || radius > MAX_SIGN_RADIUS) {
                        throw new IllegalArgumentException("radius must be between 1 and " + MAX_SIGN_RADIUS);
                    }
                    int limit = boundedLimit(request.optionalInt("limit", DEFAULT_SIGN_LIMIT), MAX_SIGN_LIMIT);
                    return ClientThread.call(() -> SignScanner.scan(minecraft, radius, limit));
                });
        MiningRoutes.register(table, minecraft);
        table.register("/world/info",
                "Dimension, game time and time of day (ticks, 24000 per day; absent in clockless dimensions), weather,"
                        + " biome, block and sky light level at the player's feet, and the player's chunk.",
                JsonSchema.empty(), true, request -> ClientThread.call(() -> WorldInfoReader.read(minecraft)));
    }

    private static int boundedLimit(int limit, int maximum) {
        if (limit < 1 || limit > maximum) {
            throw new IllegalArgumentException("limit must be between 1 and " + maximum);
        }
        return limit;
    }

    private static JsonSchema entitySelectorSchema() {
        return JsonSchema.object()
                .integer("id", "Entity id from /world/entities", false)
                .string("types", "Filter like /world/entities: players, hostile, items and/or type ids", false)
                .string("name", "Case-insensitive substring of the entity's displayed name", false);
    }

    private static EntityInteraction.EntitySelector entitySelector(ApiRequest request) {
        return new EntityInteraction.EntitySelector(
                request.has("id") ? request.requiredInt("id") : null,
                request.optionalString("types", ""),
                request.has("name") ? request.requiredString("name") : null);
    }
}
