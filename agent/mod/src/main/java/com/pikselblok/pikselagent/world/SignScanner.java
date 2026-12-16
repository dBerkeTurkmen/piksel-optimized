package com.pikselblok.pikselagent.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

/** Reads sign texts from the block entities of loaded chunks. Client thread only. */
final class SignScanner {
    private static final int CHUNK_SIZE = 16;

    private SignScanner() {}

    static JsonObject scan(Minecraft minecraft, int radius, int limit) {
        ClientLevel level = WorldAccess.requireLevel(minecraft);
        Vec3 center = WorldAccess.requirePlayer(minecraft).position();
        double radiusSquared = (double) radius * radius;
        NearestCollector<JsonObject> nearest = new NearestCollector<>(limit);
        int minChunkX = Math.floorDiv((int) Math.floor(center.x) - radius, CHUNK_SIZE);
        int maxChunkX = Math.floorDiv((int) Math.floor(center.x) + radius, CHUNK_SIZE);
        int minChunkZ = Math.floorDiv((int) Math.floor(center.z) - radius, CHUNK_SIZE);
        int maxChunkZ = Math.floorDiv((int) Math.floor(center.z) + radius, CHUNK_SIZE);
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (!(blockEntity instanceof SignBlockEntity sign)) {
                        continue;
                    }
                    double distanceSquared = center.distanceToSqr(
                            sign.getBlockPos().getX() + 0.5, sign.getBlockPos().getY() + 0.5,
                            sign.getBlockPos().getZ() + 0.5);
                    if (distanceSquared <= radiusSquared) {
                        nearest.offer(distanceSquared, SignJson.located(sign, Math.sqrt(distanceSquared)));
                    }
                }
            }
        }
        JsonArray signs = new JsonArray();
        nearest.nearestFirst().forEach(signs::add);
        JsonObject json = new JsonObject();
        json.addProperty("radius", radius);
        json.addProperty("returned", signs.size());
        json.addProperty("moreExist", nearest.droppedAny());
        json.add("signs", signs);
        return json;
    }
}
