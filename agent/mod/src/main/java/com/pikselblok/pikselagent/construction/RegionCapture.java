package com.pikselblok.pikselagent.construction;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** /build/capture: copies a box of loaded blocks into Sponge v3 schematic NBT. Block entities are not copied. */
final class RegionCapture {
    static final long MAX_CELLS = 2_000_000L;

    record Captured(byte[] fileBytes, int width, int height, int length, int nonAirBlocks) {}

    private RegionCapture() {}

    /** Reads on the client thread; the caller writes the file elsewhere. */
    static Captured capture(ClientLevel level, BlockPos from, BlockPos to) {
        BlockPos min = BlockPos.min(from, to);
        BlockPos max = BlockPos.max(from, to);
        int width = max.getX() - min.getX() + 1;
        int height = max.getY() - min.getY() + 1;
        int length = max.getZ() - min.getZ() + 1;
        if ((long) width * height * length > MAX_CELLS) {
            throw new IllegalArgumentException("box has " + (long) width * height * length + " cells, max " + MAX_CELLS);
        }
        if (min.getY() < level.getMinY() || max.getY() > level.getMaxY()) {
            throw new IllegalArgumentException("box leaves the world height " + level.getMinY() + ".." + level.getMaxY());
        }
        for (int chunkX = min.getX() >> 4; chunkX <= max.getX() >> 4; chunkX++) {
            for (int chunkZ = min.getZ() >> 4; chunkZ <= max.getZ() >> 4; chunkZ++) {
                if (!level.hasChunk(chunkX, chunkZ)) {
                    throw new IllegalStateException("chunk " + chunkX + " " + chunkZ
                            + " is not loaded; move closer so the client sees the whole box");
                }
            }
        }
        String[] states = new String[width * height * length];
        int nonAir = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        Map<BlockState, String> textByState = new IdentityHashMap<>();
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < length; z++) {
                for (int x = 0; x < width; x++) {
                    cursor.set(min.getX() + x, min.getY() + y, min.getZ() + z);
                    BlockState state = level.getBlockState(cursor);
                    if (!state.isAir()) {
                        nonAir++;
                    }
                    states[x + z * width + y * width * length] =
                            textByState.computeIfAbsent(state, known -> BuildStates.text(known).format());
                }
            }
        }
        byte[] bytes = NbtCodec.writeCompressed("",
                SpongeSchematicFormat.write(width, height, length, states, SharedConstants.getCurrentVersion().dataVersion().version()));
        return new Captured(bytes, width, height, length, nonAir);
    }
}
