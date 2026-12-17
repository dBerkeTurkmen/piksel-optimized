package com.pikselblok.pikselagent.motion;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The client level as the flight planner sees it, each block classified once per search. Client thread only. */
final class ClientLevelFlightSpace implements FlightSpace {
    private final ClientLevel level;
    private final Map<Long, Boolean> openByKey = new HashMap<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    ClientLevelFlightSpace(ClientLevel level) {
        this.level = level;
    }

    @Override
    public boolean isOpen(int x, int y, int z) {
        long key = ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
        return openByKey.computeIfAbsent(key, ignored -> classify(x, y, z));
    }

    // Same reason as pathfinding's ClientLevelPathWorld: the fluid tags are deprecated on 26.4 without a replacement
    // that also compiles on the older editions.
    @SuppressWarnings("deprecation")
    private boolean classify(int x, int y, int z) {
        if (y < level.getMinY()) {
            return false;
        }
        if (y > level.getMaxY()) {
            return true;
        }
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return false;
        }
        cursor.set(x, y, z);
        BlockState state = level.getBlockState(cursor);
        if (state.getFluidState().is(FluidTags.LAVA)
                || state.is(BlockTags.FIRE)
                || state.is(Blocks.COBWEB)
                || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.SWEET_BERRY_BUSH)) {
            return false;
        }
        return state.getCollisionShape(level, cursor).isEmpty();
    }
}
