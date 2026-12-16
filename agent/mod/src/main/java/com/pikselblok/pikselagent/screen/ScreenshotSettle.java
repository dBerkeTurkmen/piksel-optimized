package com.pikselblok.pikselagent.screen;

import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.concurrent.TimeUnit;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.player.LocalPlayer;

/**
 * Decides when the world around the player is fully rendered. The wait loop runs on the HTTP thread and only hops to
 * the client thread for short snapshot reads, so the render loop is never blocked.
 */
final class ScreenshotSettle {
    private static final long POLL_INTERVAL_MILLIS = 40;
    private static final int REQUIRED_STABLE_POLLS = 3;
    private static final int MAX_CHECKED_CHUNK_RADIUS = 6;
    private static final boolean SODIUM_LOADED = FabricLoader.getInstance().isModLoaded("sodium");
    private static final int NEAR_SECTION_BLOCKS = 48;
    private static final double POSITION_TOLERANCE_BLOCKS = 0.6;

    /** Optional expected position of the teleport; all three coordinates are set together or not at all. */
    record ExpectedPosition(double x, double y, double z) {}

    record Request(long timeoutMillis, long minimumSettleMillis, ExpectedPosition expectedPosition) {
        static Request fromApiRequest(ApiRequest request) {
            ExpectedPosition expected = null;
            if (request.has("expectX") || request.has("expectY") || request.has("expectZ")) {
                if (!(request.has("expectX") && request.has("expectY") && request.has("expectZ"))) {
                    throw new IllegalArgumentException("expectX, expectY and expectZ must be given together");
                }
                expected = new ExpectedPosition(
                        request.requiredDouble("expectX"),
                        request.requiredDouble("expectY"),
                        request.requiredDouble("expectZ"));
            }
            return new Request(
                    request.optionalLong("timeoutMs", 8000),
                    request.optionalLong("minSettleMs", 150),
                    expected);
        }
    }

    record Result(boolean settled, long settleMillis, String blocker) {}

    /** {@code blocker} names the first signal that is not yet satisfied; empty when ready. */
    private record Snapshot(boolean ready, int visibleSectionCount, String blocker) {}

    private ScreenshotSettle() {}

    static Result await(Minecraft minecraft, Request request) {
        long startNanos = System.nanoTime();
        int stablePolls = 0;
        int previousVisibleSectionCount = -1;
        String lastBlocker = "";
        while (true) {
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
            Snapshot snapshot = ClientThread.call(() -> snapshot(minecraft, request.expectedPosition()));
            boolean stable = snapshot.ready() && snapshot.visibleSectionCount() == previousVisibleSectionCount;
            stablePolls = snapshot.ready() ? (stable ? stablePolls + 1 : 1) : 0;
            previousVisibleSectionCount = snapshot.visibleSectionCount();
            lastBlocker = snapshot.ready() && !stable ? "visible sections changing" : snapshot.blocker();
            if (stablePolls >= REQUIRED_STABLE_POLLS && elapsedMillis >= request.minimumSettleMillis()) {
                return new Result(true, elapsedMillis, "");
            }
            if (elapsedMillis >= request.timeoutMillis()) {
                return new Result(false, elapsedMillis, lastBlocker);
            }
            sleepQuietly(POLL_INTERVAL_MILLIS);
        }
    }

    private static Snapshot snapshot(Minecraft minecraft, ExpectedPosition expectedPosition) {
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            return new Snapshot(false, 0, "no player or level");
        }
        if (expectedPosition != null && !isNear(player, expectedPosition)) {
            return new Snapshot(false, 0, "teleport not arrived");
        }
        String blocker = surroundingChunksLoaded(minecraft, level, player)
                ? rendererBlocker(minecraft, player)
                : "chunks not loaded";
        int visibleSectionCount =
                SODIUM_LOADED ? SodiumRendererSignals.visibleSectionCount() : GameVersionBridge.visibleSections(minecraft.levelRenderer).size();
        return new Snapshot(blocker.isEmpty(), visibleSectionCount, blocker);
    }

    private static String rendererBlocker(Minecraft minecraft, LocalPlayer player) {
        if (SODIUM_LOADED) {
            return SodiumRendererSignals.blocker(player);
        }
        LevelRenderer levelRenderer = minecraft.levelRenderer;
        if (!levelRenderer.hasRenderedAllSections()) {
            return "section compile queue not empty";
        }
        // Right after a teleport the renderer still lists sections of the old position until it rebuilds the list.
        if (!hasVisibleSectionNear(levelRenderer, player)) {
            return "renderer has not rebuilt visible sections";
        }
        return visibleSectionsUploaded(levelRenderer) ? "" : "visible sections not compiled or uploaded";
    }

    private static boolean isNear(LocalPlayer player, ExpectedPosition expected) {
        return Math.abs(player.getX() - expected.x()) <= POSITION_TOLERANCE_BLOCKS
                && Math.abs(player.getY() - expected.y()) <= POSITION_TOLERANCE_BLOCKS
                && Math.abs(player.getZ() - expected.z()) <= POSITION_TOLERANCE_BLOCKS;
    }

    private static boolean surroundingChunksLoaded(Minecraft minecraft, ClientLevel level, LocalPlayer player) {
        int radius = Math.min(minecraft.options.renderDistance().get(), MAX_CHECKED_CHUNK_RADIUS);
        int centerChunkX = player.getBlockX() >> 4;
        int centerChunkZ = player.getBlockZ() >> 4;
        for (int chunkX = centerChunkX - radius; chunkX <= centerChunkX + radius; chunkX++) {
            for (int chunkZ = centerChunkZ - radius; chunkZ <= centerChunkZ + radius; chunkZ++) {
                // ClientLevel.hasChunk is hard-wired to true, so ask the chunk cache for a fully received chunk.
                if (level.getChunkSource().getChunkNow(chunkX, chunkZ) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean hasVisibleSectionNear(LevelRenderer levelRenderer, LocalPlayer player) {
        for (RenderSection section : GameVersionBridge.visibleSections(levelRenderer)) {
            BlockPos origin = section.getRenderOrigin();
            if (Math.abs(origin.getX() - player.getBlockX()) <= NEAR_SECTION_BLOCKS
                    && Math.abs(origin.getZ() - player.getBlockZ()) <= NEAR_SECTION_BLOCKS) {
                return true;
            }
        }
        return false;
    }

    /** A section is only drawable once its mesh is compiled and each non-empty layer reached the GPU. */
    private static boolean visibleSectionsUploaded(LevelRenderer levelRenderer) {
        for (RenderSection section : GameVersionBridge.visibleSections(levelRenderer)) {
            SectionMesh mesh = section.getSectionMesh();
            if (mesh == CompiledSectionMesh.UNCOMPILED) {
                return false;
            }
            if (mesh instanceof CompiledSectionMesh compiledMesh && !allLayersUploaded(compiledMesh)) {
                return false;
            }
        }
        return true;
    }

    private static boolean allLayersUploaded(CompiledSectionMesh mesh) {
        for (ChunkSectionLayer layer : ChunkSectionLayer.values()) {
            if (!mesh.isEmpty(layer) && !GameVersionBridge.layerUploaded(mesh, layer)) {
                return false;
            }
        }
        return true;
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted", exception);
        }
    }
}
