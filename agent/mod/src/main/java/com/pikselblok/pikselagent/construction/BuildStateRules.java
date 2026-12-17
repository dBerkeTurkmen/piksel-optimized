package com.pikselblok.pikselagent.construction;

import java.util.Map;
import java.util.Set;

/**
 * What the builder needs to know about a target state beyond its block: which properties the placement click decides
 * (and so are verified), which states the game places by itself, and how many items a state takes.
 */
final class BuildStateRules {
    /**
     * Properties the click decides: clicked face, hit point, look direction. Neighbour-driven properties (stair shape,
     * fence and wall connections, waterlogged, powered, open, lit) change as the build goes on and are not verified.
     */
    private static final Set<String> CLICK_DECIDED_PROPERTIES = Set.of("facing", "half", "type", "axis", "rotation",
            "face", "hinge", "attachment", "hanging", "orientation", "vertical_direction");
    /** Properties raised by clicking the same item onto the placed block again; their value is the item count. */
    private static final Set<String> STACKED_COUNT_PROPERTIES =
            Set.of("candles", "pickles", "layers", "eggs", "flower_amount", "segment_amount");
    private static final Set<String> UNPLACEABLE_BLOCKS = Set.of("minecraft:piston_head", "minecraft:moving_piston",
            "minecraft:structure_void", "minecraft:barrier", "minecraft:light", "minecraft:bubble_column",
            "minecraft:nether_portal", "minecraft:end_portal", "minecraft:end_gateway", "minecraft:fire",
            "minecraft:soul_fire", "minecraft:water", "minecraft:lava", "minecraft:frosted_ice");

    private BuildStateRules() {}

    /** The upper half of doors and tall plants and the head of beds appear when the other part is placed. */
    static boolean isPlacedWithItsOtherPart(BlockStateText state) {
        return "upper".equals(state.properties().get("half")) || "head".equals(state.properties().get("part"));
    }

    static boolean isUnplaceable(BlockStateText state) {
        return UNPLACEABLE_BLOCKS.contains(state.blockId());
    }

    static boolean isDoubleSlab(BlockStateText state) {
        return "double".equals(state.properties().get("type")) && state.blockId().endsWith("_slab");
    }

    /** Items one target cell consumes: 2 for a double slab, the count for candles, pickles, snow layers and such. */
    static int itemCount(BlockStateText state) {
        if (isPlacedWithItsOtherPart(state) || state.isAir()) {
            return 0;
        }
        if (isDoubleSlab(state)) {
            return 2;
        }
        for (Map.Entry<String, String> property : state.properties().entrySet()) {
            if (STACKED_COUNT_PROPERTIES.contains(property.getKey())) {
                return parseCount(property.getValue());
            }
        }
        return 1;
    }

    /** The state the first click should produce: a single bottom slab or a count of 1 for stacked blocks. */
    static BlockStateText firstClickState(BlockStateText target) {
        if (isDoubleSlab(target)) {
            return target.withProperty("type", "bottom");
        }
        for (String property : target.properties().keySet()) {
            if (STACKED_COUNT_PROPERTIES.contains(property)) {
                return target.withProperty(property, "1");
            }
        }
        return target;
    }

    /** Same block and same click-decided properties; chests' "type" (single/left/right) follows the neighbours. */
    static boolean clickDecidedPropertiesMatch(BlockStateText actual, BlockStateText wanted) {
        if (!actual.blockId().equals(wanted.blockId())) {
            return false;
        }
        boolean chest = wanted.blockId().endsWith("chest");
        for (Map.Entry<String, String> property : wanted.properties().entrySet()) {
            String name = property.getKey();
            if (!CLICK_DECIDED_PROPERTIES.contains(name) || (chest && name.equals("type"))) {
                continue;
            }
            if (!property.getValue().equals(actual.properties().get(name))) {
                return false;
            }
        }
        return true;
    }

    /** Complete for the builder: click-decided properties match, and so do the stacked counts and slab doubling. */
    static boolean isComplete(BlockStateText actual, BlockStateText wanted) {
        if (!clickDecidedPropertiesMatch(actual, wanted)) {
            return false;
        }
        for (String property : STACKED_COUNT_PROPERTIES) {
            String wantedCount = wanted.properties().get(property);
            if (wantedCount != null && !wantedCount.equals(actual.properties().get(property))) {
                return false;
            }
        }
        return true;
    }

    /** True when one more click of the same item on the placed block moves it towards the target. */
    static boolean needsAnotherStackClick(BlockStateText actual, BlockStateText wanted) {
        if (!actual.blockId().equals(wanted.blockId())) {
            return false;
        }
        if (isDoubleSlab(wanted)) {
            return !"double".equals(actual.properties().get("type"));
        }
        for (String property : STACKED_COUNT_PROPERTIES) {
            String wantedCount = wanted.properties().get(property);
            String actualCount = actual.properties().get(property);
            if (wantedCount != null && actualCount != null && parseCount(actualCount) < parseCount(wantedCount)) {
                return true;
            }
        }
        return false;
    }

    private static int parseCount(String value) {
        try {
            return Math.max(1, Integer.parseInt(value));
        } catch (NumberFormatException exception) {
            return 1;
        }
    }
}
