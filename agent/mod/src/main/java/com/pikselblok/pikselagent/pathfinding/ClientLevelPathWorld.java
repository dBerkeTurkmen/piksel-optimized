package com.pikselblok.pikselagent.pathfinding;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The client level as the planner sees it, each cell classified once per search. Client thread only. */
final class ClientLevelPathWorld implements PathWorld {
    /** Carpet, one snow layer, lily pad: stepped over without a jump, so they count as open. */
    private static final double LOW_SHAPE_MAX_HEIGHT = 0.2;
    /** Narrower than this on either axis (open trapdoor, door, pane edge-on) is no floor to stand on. */
    private static final double MIN_STANDABLE_WIDTH = 0.5;

    private final ClientLevel level;
    private final Map<Long, PathCell> cellsByKey = new HashMap<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    ClientLevelPathWorld(ClientLevel level) {
        this.level = level;
    }

    @Override
    public PathCell cellAt(int x, int y, int z) {
        return cellsByKey.computeIfAbsent(PathNode.packKey(x, y, z), key -> classify(x, y, z));
    }

    // 26.4 deprecates the fluid tags but has no replacement that also compiles on 26.3 and 1.21.11 (it dropped
    // the flowing fluids and Fluid.isSame), and the tags still mean exactly "any water" and "any lava".
    @SuppressWarnings("deprecation")
    private PathCell classify(int x, int y, int z) {
        if (y < level.getMinY()) {
            return PathCell.UNLOADED;
        }
        if (y > level.getMaxY()) {
            return PathCell.OPEN;
        }
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return PathCell.UNLOADED;
        }
        cursor.set(x, y, z);
        BlockState state = level.getBlockState(cursor);
        FluidState fluid = state.getFluidState();
        if (fluid.is(FluidTags.LAVA)) {
            return PathCell.LAVA;
        }
        if (isDangerous(state)) {
            return PathCell.DANGER;
        }
        boolean water = fluid.is(FluidTags.WATER);
        if (state.is(BlockTags.CLIMBABLE) && !state.is(Blocks.SCAFFOLDING)) {
            return water ? PathCell.WATER : PathCell.OPEN;
        }
        VoxelShape shape = state.getCollisionShape(level, cursor);
        if (shape.isEmpty() || shape.max(Direction.Axis.Y) <= LOW_SHAPE_MAX_HEIGHT) {
            return water ? PathCell.WATER : PathCell.OPEN;
        }
        if (shape.max(Direction.Axis.Y) > 1.0) {
            return PathCell.BLOCKED;
        }
        double width = shape.max(Direction.Axis.X) - shape.min(Direction.Axis.X);
        double depth = shape.max(Direction.Axis.Z) - shape.min(Direction.Axis.Z);
        return width >= MIN_STANDABLE_WIDTH && depth >= MIN_STANDABLE_WIDTH ? PathCell.SUPPORT : PathCell.BLOCKED;
    }

    private static boolean isDangerous(BlockState state) {
        return state.is(BlockTags.FIRE)
                || state.is(BlockTags.CAMPFIRES)
                || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.CACTUS)
                || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.COBWEB)
                || state.is(Blocks.WITHER_ROSE)
                || state.is(Blocks.POINTED_DRIPSTONE);
    }
}
