package com.pikselblok.pikselagent.reflex;

import com.pikselblok.pikselagent.pathfinding.PathCell;
import com.pikselblok.pikselagent.pathfinding.PathWorld;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The client level reduced to what {@link HazardPlanner} needs. Kept apart from the path planner's own adapter so
 * the two can change independently. Client thread only.
 */
final class LevelHazardWorld implements PathWorld {
    /** Carpet, one snow layer, lily pad: walked over without a jump, so they count as open. */
    private static final double LOW_SHAPE_MAX_HEIGHT = 0.2;

    private final ClientLevel level;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    LevelHazardWorld(ClientLevel level) {
        this.level = level;
    }

    // The fluid tags are deprecated in 26.4 but are the only form that also compiles on 26.3 and 1.21.11.
    @SuppressWarnings("deprecation")
    @Override
    public PathCell cellAt(int x, int y, int z) {
        if (y < level.getMinY() || !level.hasChunk(x >> 4, z >> 4)) {
            return PathCell.UNLOADED;
        }
        if (y > level.getMaxY()) {
            return PathCell.OPEN;
        }
        cursor.set(x, y, z);
        BlockState state = level.getBlockState(cursor);
        FluidState fluid = state.getFluidState();
        if (fluid.is(FluidTags.LAVA)) {
            return PathCell.LAVA;
        }
        if (isDamaging(state)) {
            return PathCell.DANGER;
        }
        VoxelShape shape = state.getCollisionShape(level, cursor);
        if (shape.isEmpty() || shape.max(Direction.Axis.Y) <= LOW_SHAPE_MAX_HEIGHT) {
            return fluid.is(FluidTags.WATER) ? PathCell.WATER : PathCell.OPEN;
        }
        return PathCell.SUPPORT;
    }

    private static boolean isDamaging(BlockState state) {
        return state.is(BlockTags.FIRE)
                || state.is(BlockTags.CAMPFIRES)
                || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.CACTUS)
                || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.WITHER_ROSE)
                || state.is(Blocks.POINTED_DRIPSTONE);
    }
}
