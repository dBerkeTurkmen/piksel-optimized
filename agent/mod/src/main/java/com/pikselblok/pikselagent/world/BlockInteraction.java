package com.pikselblok.pikselagent.world;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.ContainerClickType;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Right-clicks a block face with the main hand, the way the use key does: places the held block, opens a crafting
 * table or chest, flips a lever. The player turns to the point first, since servers and anti-cheats check the view.
 * Client thread only.
 */
final class BlockInteraction {
    private static final int HOTBAR_SIZE = 9;
    // Wide enough to reach the ground from a tree stump Baritone left the player standing on; reach still limits it.
    private static final int PLACE_SEARCH_RADIUS = 3;
    private static final int PLACE_SEARCH_DOWN = 3;
    private static final int PLACE_SEARCH_UP = 2;
    private static final Direction[] FLOOR_ONLY = {Direction.DOWN};
    private static final Direction[] SUPPORT_SEARCH_ORDER = {
        Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP
    };

    private BlockInteraction() {}

    static JsonObject useOnBlock(
            Minecraft minecraft, BlockPos position, @Nullable Direction requestedFace, @Nullable String itemId) {
        LocalPlayer player = WorldAccess.requirePlayer(minecraft);
        Direction face = requestedFace != null
                ? requestedFace
                : Direction.getApproximateNearest(player.getEyePosition().subtract(Vec3.atCenterOf(position)));
        ClientLevel level = WorldAccess.requireLevel(minecraft);
        if (!level.isLoaded(position)) {
            throw new IllegalStateException("chunk of " + position.toShortString() + " is not loaded");
        }
        if (!player.isWithinBlockInteractionRange(position, 0)) {
            throw new IllegalStateException(position.toShortString() + " is out of reach ("
                    + player.blockInteractionRange() + " blocks); walk closer first");
        }
        if (itemId != null) {
            selectItemInHotbar(minecraft, player, itemId);
        }
        Vec3 hitPoint = Vec3.atCenterOf(position).add(face.getUnitVec3().scale(0.5));
        lookAt(player, hitPoint);
        InteractionResult interaction = requireGameMode(minecraft)
                .useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(hitPoint, face, position, false));
        // No arm swing here: 26.4 dropped the serverbound swing packet and changed swing(), so it would differ per version.
        JsonObject result = new JsonObject();
        result.addProperty("result", interaction.getClass().getSimpleName());
        result.addProperty("consumed", interaction.consumesAction());
        result.add("clicked", BlockJson.at(level, position));
        result.add("adjacent", BlockJson.at(level, position.relative(face)));
        return result;
    }

    static JsonObject placeBlock(Minecraft minecraft, String itemId, @Nullable BlockPos requestedTarget) {
        LocalPlayer player = WorldAccess.requirePlayer(minecraft);
        ClientLevel level = WorldAccess.requireLevel(minecraft);
        Placement placement = (requestedTarget != null
                        ? placementAgainstNeighbour(player, level, requestedTarget, SUPPORT_SEARCH_ORDER)
                        : findPlacement(player, level))
                .orElseThrow(() -> new IllegalStateException(
                        "no free spot next to a solid block face in reach; move and retry"));
        JsonObject result = useOnBlock(minecraft, placement.support(), placement.face(), itemId);
        result.add("placedAt", BlockJson.at(level, placement.target()));
        return result;
    }

    private record Placement(BlockPos target, BlockPos support, Direction face) {}

    // Nearest air cell outside the player's box standing on a solid floor; only when there is none, one against a wall
    // or ceiling (a 1x1 shaft Baritone dug down has nothing else). Floor first, because a table hung on a wall up in a
    // tree canopy is one Baritone later cannot path back to.
    private static Optional<Placement> findPlacement(LocalPlayer player, ClientLevel level) {
        BlockPos feet = player.blockPosition();
        List<BlockPos> candidates = BlockPos.betweenClosedStream(
                        feet.offset(-PLACE_SEARCH_RADIUS, -PLACE_SEARCH_DOWN, -PLACE_SEARCH_RADIUS),
                        feet.offset(PLACE_SEARCH_RADIUS, PLACE_SEARCH_UP, PLACE_SEARCH_RADIUS))
                .map(BlockPos::immutable)
                .sorted(Comparator.comparingDouble(candidate -> candidate.distToCenterSqr(player.position())))
                .toList();
        for (Direction[] supportDirections : List.of(FLOOR_ONLY, SUPPORT_SEARCH_ORDER)) {
            for (BlockPos candidate : candidates) {
                Optional<Placement> placement = placementAgainstNeighbour(player, level, candidate, supportDirections);
                if (placement.isPresent()) {
                    return placement;
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<Placement> placementAgainstNeighbour(
            LocalPlayer player, ClientLevel level, BlockPos target, Direction[] supportDirections) {
        if (!level.getBlockState(target).isAir() || player.getBoundingBox().intersects(new AABB(target))) {
            return Optional.empty();
        }
        for (Direction towardsSupport : supportDirections) {
            BlockPos support = target.relative(towardsSupport);
            Direction clickedFace = towardsSupport.getOpposite();
            BlockState supportState = level.getBlockState(support);
            // Right-clicking a crafting table or chest opens it instead of placing against it.
            if (supportState.isFaceSturdy(level, support, clickedFace)
                    && supportState.getMenuProvider(level, support) == null
                    && player.isWithinBlockInteractionRange(support, 0)) {
                return Optional.of(new Placement(target, support, clickedFace));
            }
        }
        return Optional.empty();
    }

    // Hotbar first; otherwise swap the item from the main inventory into the selected hotbar slot, as the number keys do.
    private static void selectItemInHotbar(Minecraft minecraft, LocalPlayer player, String requestedItemId) {
        String itemId = requestedItemId.contains(":") ? requestedItemId : "minecraft:" + requestedItemId;
        Inventory inventory = player.getInventory();
        for (int hotbarSlot = 0; hotbarSlot < HOTBAR_SIZE; hotbarSlot++) {
            if (GameVersionBridge.itemId(inventory.getItem(hotbarSlot)).equals(itemId)) {
                inventory.setSelectedSlot(hotbarSlot);
                return;
            }
        }
        if (!(player.containerMenu instanceof InventoryMenu)) {
            throw new IllegalStateException(itemId + " is not in the hotbar; close the open screen so it can be moved");
        }
        int mainSlot = Stream.iterate(HOTBAR_SIZE, slot -> slot < Inventory.INVENTORY_SIZE, slot -> slot + 1)
                .filter(slot -> GameVersionBridge.itemId(inventory.getItem(slot)).equals(itemId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no " + itemId + " in the inventory"));
        // Main inventory slots 9..35 have the same index in the player menu.
        GameVersionBridge.clickContainerSlot(requireGameMode(minecraft), player.inventoryMenu.containerId, mainSlot,
                inventory.getSelectedSlot(), ContainerClickType.SWAP, player);
    }

    private static void lookAt(LocalPlayer player, Vec3 point) {
        Vec3 delta = point.subtract(player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        player.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        player.setXRot((float) Math.toDegrees(-Math.atan2(delta.y, horizontal)));
    }

    private static MultiPlayerGameMode requireGameMode(Minecraft minecraft) {
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (gameMode == null) {
            throw new IllegalStateException("no game mode yet");
        }
        return gameMode;
    }
}
