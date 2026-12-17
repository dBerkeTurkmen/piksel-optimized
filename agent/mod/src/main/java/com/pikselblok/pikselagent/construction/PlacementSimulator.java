package com.pikselblok.pikselagent.construction;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.HangingSignItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/**
 * Finds a right-click that makes the game place exactly the wanted state: which neighbour face to click, where on that
 * face (top or bottom half for stairs and slabs, left or right for door hinges) and which way to look (stair, door,
 * furnace facing; sign rotation; floor/wall/ceiling buttons). It asks the block itself through the same
 * getStateForPlacement call the game makes, with the player's rotation set to each candidate look, so every block's
 * own rules apply without a per-block table. Looking straight at the clicked point is tried first; only when no
 * natural look works does it fall back to a set look direction. Client thread only.
 */
final class PlacementSimulator {
    record Click(BlockPos clickedPos, Direction face, Vec3 hitPoint, float yaw, float pitch, boolean natural) {
        BlockHitResult hitResult() {
            return new BlockHitResult(hitPoint, face, clickedPos, false);
        }
    }

    private static final double[][] FACE_OFFSETS = {{0, 0}, {0, 0.3}, {0, -0.3}, {0.3, 0}, {-0.3, 0}, {0.3, 0.3},
        {0.3, -0.3}, {-0.3, 0.3}, {-0.3, -0.3}};
    private static final float[] FORCED_PITCHES = {0f, 80f, -80f};
    private static final int FORCED_YAW_STEPS = 16;

    private PlacementSimulator() {}

    /** A click from {@code eye} within {@code reach}, or null when no face and look gives the wanted state. */
    static @Nullable Click find(ClientLevel level, LocalPlayer player, BuildTarget target, BlockStateText wanted,
            Vec3 eye, double reach) {
        if (!(target.item instanceof BlockItem)) {
            return null;
        }
        ItemStack stack = new ItemStack(target.item);
        float savedYaw = player.getYRot();
        float savedPitch = player.getXRot();
        try {
            Click natural = search(level, player, target, wanted, stack, eye, reach, true);
            return natural != null ? natural : search(level, player, target, wanted, stack, eye, reach, false);
        } finally {
            player.setYRot(savedYaw);
            player.setXRot(savedPitch);
        }
    }

    /** Whether some neighbour face and look direction gives the wanted state, ignoring where the player is. */
    static boolean isPossibleFromAnywhere(ClientLevel level, LocalPlayer player, BuildTarget target,
            BlockStateText wanted) {
        if (!(target.item instanceof BlockItem)) {
            return false;
        }
        float savedYaw = player.getYRot();
        float savedPitch = player.getXRot();
        try {
            return search(level, player, target, wanted, new ItemStack(target.item), player.getEyePosition(),
                    Double.POSITIVE_INFINITY, false) != null;
        } finally {
            player.setYRot(savedYaw);
            player.setXRot(savedPitch);
        }
    }

    /** The second click of a double slab or the next candle/pickle/layer: on the placed block itself. */
    static @Nullable Click stackClick(ClientLevel level, BlockPos position, Vec3 eye, double reach) {
        BlockState current = level.getBlockState(position);
        boolean topSlab = "top".equals(BuildStates.text(current).properties().get("type"));
        Direction face = topSlab ? Direction.DOWN : Direction.UP;
        double shapeTop = current.getShape(level, position).isEmpty()
                ? 0.5
                : current.getShape(level, position).max(Direction.Axis.Y);
        Vec3 hit = new Vec3(position.getX() + 0.5, position.getY() + (topSlab ? 0.5 : shapeTop), position.getZ() + 0.5);
        if (eye.distanceTo(hit) > reach) {
            return null;
        }
        return new Click(position, face, hit, yawTowards(eye, hit), pitchTowards(eye, hit), true);
    }

    private static @Nullable Click search(ClientLevel level, LocalPlayer player, BuildTarget target,
            BlockStateText wanted, ItemStack stack, Vec3 eye, double reach, boolean naturalLook) {
        for (Direction face : Direction.values()) {
            BlockPos clicked = target.position.relative(face.getOpposite());
            BlockState clickedState = level.getBlockState(clicked);
            if (clickedState.isAir() || clickedState.canBeReplaced()) {
                continue;
            }
            for (double[] offset : FACE_OFFSETS) {
                Vec3 hit = facePoint(clicked, face, offset[0], offset[1]);
                if (eye.distanceTo(hit) > reach) {
                    continue;
                }
                BlockHitResult hitResult = new BlockHitResult(hit, face, clicked, false);
                if (naturalLook) {
                    float yaw = yawTowards(eye, hit);
                    float pitch = pitchTowards(eye, hit);
                    if (placesWanted(level, player, target, wanted, stack, hitResult, yaw, pitch)) {
                        return new Click(clicked, face, hit, yaw, pitch, true);
                    }
                    continue;
                }
                for (float pitch : FORCED_PITCHES) {
                    for (int step = 0; step < FORCED_YAW_STEPS; step++) {
                        float yaw = step * (360f / FORCED_YAW_STEPS);
                        if (placesWanted(level, player, target, wanted, stack, hitResult, yaw, pitch)) {
                            return new Click(clicked, face, hit, yaw, pitch, false);
                        }
                    }
                }
            }
        }
        return null;
    }

    private static boolean placesWanted(ClientLevel level, LocalPlayer player, BuildTarget target,
            BlockStateText wanted, ItemStack stack, BlockHitResult hit, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setXRot(pitch);
        BlockPlaceContext context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit);
        if (!context.canPlace() || !context.getClickedPos().equals(target.position)) {
            return false;
        }
        Block wantedBlock = target.state.getBlock();
        BlockState placed = wantedBlock.getStateForPlacement(context);
        if (placed == null || !placed.canSurvive(level, target.position)
                || !level.isUnobstructed(placed, target.position, CollisionContext.empty())) {
            return false;
        }
        if (target.item instanceof StandingAndWallBlockItem standingAndWall
                && !standingAndWallPicks(standingAndWall, wantedBlock, context)) {
            return false;
        }
        return BuildStateRules.clickDecidedPropertiesMatch(BuildStates.text(placed), wanted);
    }

    /**
     * Torches, signs, banners, heads and hanging signs share one item for the floor (or ceiling) block and the wall
     * block. The item takes the first look direction that is not straight away from the attachment side: the
     * attachment side itself gives the floor/ceiling block, any other the wall block.
     */
    private static boolean standingAndWallPicks(StandingAndWallBlockItem item, Block wantedBlock,
            BlockPlaceContext context) {
        Direction attachment = item instanceof HangingSignItem ? Direction.UP : Direction.DOWN;
        Direction first = null;
        for (Direction direction : context.getNearestLookingDirections()) {
            if (direction != attachment.getOpposite()) {
                first = direction;
                break;
            }
        }
        boolean wantsAttachmentBlock = wantedBlock == item.getBlock();
        return wantsAttachmentBlock == (first == attachment);
    }

    private static Vec3 facePoint(BlockPos clicked, Direction face, double u, double v) {
        Vec3 center = Vec3.atCenterOf(clicked).add(face.getUnitVec3().scale(0.5));
        return switch (face.getAxis()) {
            case Y -> center.add(u, 0, v);
            case X -> center.add(0, v, u);
            case Z -> center.add(u, v, 0);
        };
    }

    static float yawTowards(Vec3 eye, Vec3 point) {
        Vec3 delta = point.subtract(eye);
        return (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
    }

    static float pitchTowards(Vec3 eye, Vec3 point) {
        Vec3 delta = point.subtract(eye);
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        return (float) Math.toDegrees(-Math.atan2(delta.y, horizontal));
    }
}
