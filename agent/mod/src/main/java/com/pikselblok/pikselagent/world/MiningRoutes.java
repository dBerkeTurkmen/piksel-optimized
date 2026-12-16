package com.pikselblok.pikselagent.world;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

final class MiningRoutes {
    private static final int DEFAULT_MINE_TIMEOUT_MILLIS = 30_000;
    private static final int MAX_TIMEOUT_MILLIS = 120_000;
    private static final int MAX_MINE_COUNT = 256;

    private MiningRoutes() {}

    static void register(RouteTable table, Minecraft minecraft) {
        BlockBreaker breaker = new BlockBreaker();
        ClientTickEvents.END_CLIENT_TICK.register(breaker::onEndTick);
        table.register("/world/break_block",
                "Break one block by holding attack on it with the fastest hotbar tool, without moving. The block"
                        + " must be in reach with a visible face. Reports deniedByServer when the server put it back"
                        + " (protected region).",
                JsonSchema.object()
                        .integer("x", "Block X", true)
                        .integer("y", "Block Y", true)
                        .integer("z", "Block Z", true)
                        .integer("timeoutMs", "Give up after this long (default 30000, max 120000)", false)
                        .build(),
                false,
                request -> {
                    BlockPos position = new BlockPos(request.requiredInt("x"), request.requiredInt("y"), request.requiredInt("z"));
                    BlockBreaker.TargetPicker picker = (player, skipped) -> skipped.contains(position)
                            ? null
                            : targetIfVisible(minecraft, player, position);
                    return run(minecraft, breaker, picker, 1, timeout(request.optionalInt("timeoutMs", DEFAULT_MINE_TIMEOUT_MILLIS)));
                });
        table.register("/world/mine_nearby",
                "Break up to count blocks of the given ids that are in reach with a visible face, nearest first,"
                        + " standing still and using the fastest hotbar tool for each. Use it where Baritone fails:"
                        + " protected server mines refuse the blocks Baritone digs or places around the ores. Walk"
                        + " (goto) to the next face when it reports nothing left in reach. Never breaks the block"
                        + " under the player's feet. Stops after the server refuses 3 blocks in a row. Drops stay on"
                        + " the ground unless the server collects them: walk over them (/world/entities types=items).",
                JsonSchema.object()
                        .string("blocks", "Comma-separated block ids, e.g. \"stone,coal_ore,iron_ore\"", true)
                        .integer("count", "Blocks to break (default 16, max 256)", false)
                        .integer("timeoutMs", "Give up after this long (default 30000, max 120000)", false)
                        .build(),
                false,
                request -> {
                    Set<Block> blocks = BlockFinder.resolveBlocks(Arrays.asList(request.requiredString("blocks").split(",")));
                    int count = request.optionalInt("count", 16);
                    if (count < 1 || count > MAX_MINE_COUNT) {
                        throw new IllegalArgumentException("count must be 1-" + MAX_MINE_COUNT);
                    }
                    BlockBreaker.TargetPicker picker = (player, skipped) -> nearestVisible(minecraft, player, blocks, skipped);
                    return run(minecraft, breaker, picker, count, timeout(request.optionalInt("timeoutMs", DEFAULT_MINE_TIMEOUT_MILLIS)));
                });
    }

    private static int timeout(int millis) {
        if (millis < 1 || millis > MAX_TIMEOUT_MILLIS) {
            throw new IllegalArgumentException("timeoutMs must be 1-" + MAX_TIMEOUT_MILLIS);
        }
        return millis;
    }

    // Waits on the HTTP thread; the breaking itself happens in the client tick.
    private static JsonObject run(Minecraft minecraft, BlockBreaker breaker, BlockBreaker.TargetPicker picker, int count, int timeoutMillis) {
        CompletableFuture<JsonObject> result = ClientThread.call(() -> breaker.start(picker, count, timeoutMillis));
        try {
            return result.get(timeoutMillis + 5_000L, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while breaking blocks", interrupted);
        } catch (ExecutionException failed) {
            throw new IllegalStateException("breaking blocks failed: " + failed.getCause(), failed);
        } catch (TimeoutException timeout) {
            ClientThread.call(() -> {
                breaker.cancel(minecraft, "timed out");
                return null;
            });
            return result.getNow(new JsonObject());
        }
    }

    private static BlockBreaker.@Nullable Target targetIfVisible(Minecraft minecraft, LocalPlayer player, BlockPos position) {
        ClientLevel level = WorldAccess.requireLevel(minecraft);
        if (level.getBlockState(position).isAir()) {
            return null;
        }
        Direction face = BlockBreaker.visibleFace(level, player, position);
        return face == null ? null : new BlockBreaker.Target(position, face);
    }

    private static BlockBreaker.@Nullable Target nearestVisible(
            Minecraft minecraft, LocalPlayer player, Set<Block> blocks, Set<BlockPos> skipped) {
        ClientLevel level = WorldAccess.requireLevel(minecraft);
        int reach = (int) Math.ceil(player.blockInteractionRange());
        BlockPos eye = BlockPos.containing(player.getEyePosition());
        BlockPos underFeet = player.blockPosition().below();
        return BlockPos.betweenClosedStream(eye.offset(-reach, -reach, -reach), eye.offset(reach, reach, reach))
                .map(BlockPos::immutable)
                .filter(position -> !position.equals(underFeet) && !skipped.contains(position))
                .filter(position -> blocks.contains(level.getBlockState(position).getBlock()))
                .sorted(Comparator.comparingDouble(position -> position.distToCenterSqr(player.getEyePosition())))
                .map(position -> {
                    Direction face = BlockBreaker.visibleFace(level, player, position);
                    return face == null ? null : new BlockBreaker.Target(position, face);
                })
                .filter(target -> target != null)
                .findFirst()
                .orElse(null);
    }
}
