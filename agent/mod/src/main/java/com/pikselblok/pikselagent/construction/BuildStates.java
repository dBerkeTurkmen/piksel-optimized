package com.pikselblok.pikselagent.construction;

import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jspecify.annotations.Nullable;

/** Converts between {@link BlockStateText} and game block states, and transforms states like structure blocks do. */
final class BuildStates {
    private static final List<String> ATTACHED_ID_SUFFIXES = List.of("_door", "_bed", "_carpet", "ladder", "lantern",
            "_pressure_plate", "_banner", "bell", "_sign", "_button", "lever", "_rail", "rail", "torch", "_head",
            "_skull", "flower_pot", "_candle", "candle", "_coral_fan", "vine", "_sapling");

    private BuildStates() {}

    /** The block state, or IllegalArgumentException for an unknown block. Unknown properties go to {@code ignored}. */
    static BlockState parse(BlockStateText text, List<String> ignored) {
        Identifier identifier = Identifier.tryParse(text.blockId());
        if (identifier == null || !BuiltInRegistries.BLOCK.containsKey(identifier)) {
            throw new IllegalArgumentException("unknown block " + text.blockId());
        }
        Block block = BuiltInRegistries.BLOCK.getValue(identifier);
        BlockState state = block.defaultBlockState();
        for (Map.Entry<String, String> property : text.properties().entrySet()) {
            Property<?> definition = block.getStateDefinition().getProperty(property.getKey());
            BlockState changed = definition == null ? null : withValue(state, definition, property.getValue());
            if (changed == null) {
                ignored.add(text.blockId() + " " + property.getKey() + "=" + property.getValue());
            } else {
                state = changed;
            }
        }
        return state;
    }

    private static <T extends Comparable<T>> @Nullable BlockState withValue(BlockState state, Property<T> property,
            String valueName) {
        Optional<T> value = property.getValue(valueName);
        return value.map(parsed -> state.setValue(property, parsed)).orElse(null);
    }

    static BlockStateText text(BlockState state) {
        TreeMap<String, String> properties = new TreeMap<>();
        GameVersionBridge.forEachBlockProperty(state, properties::put);
        return new BlockStateText(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), properties);
    }

    static BlockState transform(BlockState state, PlanTransform transform) {
        Mirror mirror = switch (transform.mirroring()) {
            case LEFT_RIGHT -> Mirror.LEFT_RIGHT;
            case FRONT_BACK -> Mirror.FRONT_BACK;
            case NONE -> Mirror.NONE;
        };
        Rotation rotation = switch (transform.clockwiseQuarterTurns()) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
        return state.mirror(mirror).rotate(rotation);
    }

    static String itemId(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    static BuildOrder.Kind kindOf(BlockState state, BlockStateText text) {
        if (state.getBlock() instanceof FallingBlock) {
            return BuildOrder.Kind.GRAVITY;
        }
        if (state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) {
            return BuildOrder.Kind.ATTACHED;
        }
        for (String suffix : ATTACHED_ID_SUFFIXES) {
            if (text.blockId().endsWith(suffix)) {
                return BuildOrder.Kind.ATTACHED;
            }
        }
        return BuildOrder.Kind.STRUCTURAL;
    }
}
