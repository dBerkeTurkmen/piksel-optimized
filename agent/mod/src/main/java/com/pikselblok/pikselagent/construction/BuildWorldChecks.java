package com.pikselblok.pikselagent.construction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** What the world around a target allows right now. Client thread only. */
final class BuildWorldChecks {
    enum Readiness {
        /** The cell already holds the target (as far as the click decides it). */
        COMPLETE,
        /** Free (air or replaceable like grass) and something to click is next to it. */
        PLACE,
        /** Holds the target block with too low a count, or a single slab of a double slab. */
        STACK_CLICK,
        /** Holds something else that must go first (replace on, a repair, or an air target). */
        BREAK,
        /** Not placeable yet: no neighbour to click, a gravity block over air, or an unloaded chunk. */
        WAIT,
        /** Holds something else and replace is off. */
        OCCUPIED
    }

    private BuildWorldChecks() {}

    static Readiness readiness(ClientLevel level, BuildTarget target, boolean replace) {
        BlockPos position = target.position;
        if (!level.isLoaded(position)) {
            return Readiness.WAIT;
        }
        BlockState current = level.getBlockState(position);
        if (target.text.isAir()) {
            return current.isAir() ? Readiness.COMPLETE : replace ? Readiness.BREAK : Readiness.OCCUPIED;
        }
        BlockStateText currentText = BuildStates.text(current);
        if (!target.breakRequested && BuildStateRules.isComplete(currentText, target.text)) {
            return Readiness.COMPLETE;
        }
        if (!target.breakRequested && BuildStateRules.needsAnotherStackClick(currentText, target.text)) {
            return Readiness.STACK_CLICK;
        }
        if (!current.isAir() && !current.canBeReplaced()) {
            return replace || target.breakRequested ? Readiness.BREAK : Readiness.OCCUPIED;
        }
        if (target.kind == BuildOrder.Kind.GRAVITY && !isSolid(level, position.below())) {
            return Readiness.WAIT;
        }
        return hasClickableNeighbour(level, position) ? Readiness.PLACE : Readiness.WAIT;
    }

    static boolean hasClickableNeighbour(ClientLevel level, BlockPos position) {
        for (Direction direction : Direction.values()) {
            BlockState neighbour = level.getBlockState(position.relative(direction));
            if (!neighbour.isAir() && !neighbour.canBeReplaced()) {
                return true;
            }
        }
        return false;
    }

    static boolean isSolid(ClientLevel level, BlockPos position) {
        return !level.getBlockState(position).getCollisionShape(level, position).isEmpty();
    }

    /** Feet and head free of collision and fluids, a solid floor, and neither body cell a cell of the plan. */
    static boolean isStandable(ClientLevel level, StandSpotRanking.Spot spot, Set<Long> targetCells) {
        BlockPos feet = new BlockPos(spot.x(), spot.y(), spot.z());
        BlockPos head = feet.above();
        if (!level.isLoaded(feet) || targetCells.contains(feet.asLong()) || targetCells.contains(head.asLong())) {
            return false;
        }
        return isClear(level, feet) && isClear(level, head) && isSolid(level, feet.below())
                && level.getBlockState(feet.below()).getFluidState().isEmpty();
    }

    private static boolean isClear(ClientLevel level, BlockPos position) {
        BlockState state = level.getBlockState(position);
        return state.getCollisionShape(level, position).isEmpty() && state.getFluidState().isEmpty();
    }

    /** Item id to count for every target not complete yet, sorted by id. */
    static Map<String, Integer> itemsStillNeeded(ClientLevel level, List<BuildTarget> targets) {
        Map<String, Integer> needed = new TreeMap<>();
        for (BuildTarget target : targets) {
            if (target.itemCount == 0 || !target.isPending()) {
                continue;
            }
            BlockState current = level.getBlockState(target.position);
            BlockStateText currentText = BuildStates.text(current);
            if (BuildStateRules.isComplete(currentText, target.text)) {
                continue;
            }
            int alreadyThere = currentText.blockId().equals(target.text.blockId())
                    ? BuildStateRules.itemCount(currentText) : 0;
            int count = Math.max(0, target.itemCount - alreadyThere);
            if (count > 0) {
                needed.merge(target.itemId, count, Integer::sum);
            }
        }
        return needed;
    }

    /** Air targets first, top-down (clearing before building), then the support-aware order of {@link BuildOrder}. */
    static List<BuildTarget> buildOrder(ClientLevel level, List<BuildTarget> targets) {
        List<BuildTarget> clearing = new ArrayList<>();
        List<BuildTarget> building = new ArrayList<>();
        for (BuildTarget target : targets) {
            (target.text.isAir() ? clearing : building).add(target);
        }
        clearing.sort(Comparator.comparingInt((BuildTarget target) -> -target.position.getY()));
        List<BuildOrder.Cell> cells = new ArrayList<>(building.size());
        for (BuildTarget target : building) {
            cells.add(new BuildOrder.Cell(target.position.getX(), target.position.getY(), target.position.getZ(),
                    target.kind));
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        List<Integer> indices = BuildOrder.order(cells, (x, y, z) -> isSolid(level, cursor.set(x, y, z)));
        List<BuildTarget> ordered = new ArrayList<>(targets.size());
        ordered.addAll(clearing);
        for (int index : indices) {
            ordered.add(building.get(index));
        }
        return ordered;
    }
}
