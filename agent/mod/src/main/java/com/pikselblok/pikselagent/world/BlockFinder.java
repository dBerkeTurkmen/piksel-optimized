package com.pikselblok.pikselagent.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

/** Finds blocks of given kinds in loaded chunks, nearest first. Client thread only. */
final class BlockFinder {
    private static final int SECTION_SIZE = 16;

    private record Match(BlockPos position, BlockState state) {}

    private BlockFinder() {}

    static Set<Block> resolveBlocks(Collection<String> blockIds) {
        Set<Block> blocks = new HashSet<>();
        for (String rawId : blockIds) {
            String id = rawId.strip().toLowerCase(Locale.ROOT);
            if (id.isEmpty()) {
                continue;
            }
            Identifier identifier = Identifier.tryParse(id.contains(":") ? id : "minecraft:" + id);
            if (identifier == null || !BuiltInRegistries.BLOCK.containsKey(identifier)) {
                throw new IllegalArgumentException("unknown block id " + rawId);
            }
            blocks.add(BuiltInRegistries.BLOCK.getValue(identifier));
        }
        if (blocks.isEmpty()) {
            throw new IllegalArgumentException("blocks must name at least one block id");
        }
        return blocks;
    }

    static JsonObject find(Minecraft minecraft, Set<Block> blocks, int radius, int limit) {
        ClientLevel level = WorldAccess.requireLevel(minecraft);
        Vec3 center = WorldAccess.requirePlayer(minecraft).position();
        double radiusSquared = (double) radius * radius;
        NearestCollector<Match> nearest = new NearestCollector<>(limit);
        int minChunkX = Math.floorDiv((int) Math.floor(center.x) - radius, SECTION_SIZE);
        int maxChunkX = Math.floorDiv((int) Math.floor(center.x) + radius, SECTION_SIZE);
        int minChunkZ = Math.floorDiv((int) Math.floor(center.z) - radius, SECTION_SIZE);
        int maxChunkZ = Math.floorDiv((int) Math.floor(center.z) + radius, SECTION_SIZE);
        int loadedChunks = 0;
        int missingChunks = 0;
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
                if (chunk == null) {
                    missingChunks++;
                    continue;
                }
                loadedChunks++;
                scanChunk(level, chunk, blocks, center, radiusSquared, nearest);
            }
        }
        JsonArray results = new JsonArray();
        for (Match match : nearest.nearestFirst()) {
            JsonObject json = BlockJson.stateOf(match.state());
            json.addProperty("x", match.position().getX());
            json.addProperty("y", match.position().getY());
            json.addProperty("z", match.position().getZ());
            json.addProperty("distance", center.distanceTo(Vec3.atCenterOf(match.position())));
            results.add(json);
        }
        JsonObject json = new JsonObject();
        json.addProperty("radius", radius);
        json.addProperty("returned", results.size());
        json.addProperty("moreExist", nearest.droppedAny());
        json.addProperty("chunksScanned", loadedChunks);
        json.addProperty("chunksNotLoaded", missingChunks);
        json.add("blocks", results);
        return json;
    }

    private static void scanChunk(
            ClientLevel level,
            LevelChunk chunk,
            Set<Block> blocks,
            Vec3 center,
            double radiusSquared,
            NearestCollector<Match> nearest) {
        LevelChunkSection[] sections = chunk.getSections();
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            LevelChunkSection section = sections[sectionIndex];
            if (section.hasOnlyAir() || !section.maybeHas(state -> blocks.contains(state.getBlock()))) {
                continue;
            }
            int baseY = level.getSectionYFromSectionIndex(sectionIndex) * SECTION_SIZE;
            double sectionDistanceSquared = distanceSquaredToBox(center, baseX, baseY, baseZ);
            if (sectionDistanceSquared > radiusSquared || sectionDistanceSquared > nearest.acceptanceLimitSquared()) {
                continue;
            }
            for (int localY = 0; localY < SECTION_SIZE; localY++) {
                for (int localZ = 0; localZ < SECTION_SIZE; localZ++) {
                    for (int localX = 0; localX < SECTION_SIZE; localX++) {
                        BlockState state = section.getBlockState(localX, localY, localZ);
                        if (!blocks.contains(state.getBlock())) {
                            continue;
                        }
                        position.set(baseX + localX, baseY + localY, baseZ + localZ);
                        double distanceSquared = center.distanceToSqr(
                                position.getX() + 0.5, position.getY() + 0.5, position.getZ() + 0.5);
                        if (distanceSquared <= radiusSquared) {
                            nearest.offer(distanceSquared, new Match(position.immutable(), state));
                        }
                    }
                }
            }
        }
    }

    private static double distanceSquaredToBox(Vec3 point, int minX, int minY, int minZ) {
        double deltaX = Math.max(Math.max(minX - point.x, 0), point.x - (minX + SECTION_SIZE));
        double deltaY = Math.max(Math.max(minY - point.y, 0), point.y - (minY + SECTION_SIZE));
        double deltaZ = Math.max(Math.max(minZ - point.z, 0), point.z - (minZ + SECTION_SIZE));
        return deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ;
    }
}
