package com.pikselblok.pikselagent.construction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BuildStateRulesTest {
    private static BlockStateText state(String text) {
        return BlockStateText.parse(text);
    }

    @Test
    void upperHalvesAndBedHeadsArePlacedByTheGame() {
        assertTrue(BuildStateRules.isPlacedWithItsOtherPart(state("oak_door[half=upper,facing=east]")));
        assertTrue(BuildStateRules.isPlacedWithItsOtherPart(state("red_bed[part=head,facing=north]")));
        assertFalse(BuildStateRules.isPlacedWithItsOtherPart(state("oak_stairs[half=top,facing=east]")));
        assertEquals(0, BuildStateRules.itemCount(state("oak_door[half=upper]")));
        assertEquals(1, BuildStateRules.itemCount(state("oak_door[half=lower]")));
    }

    @Test
    void itemCountsForStackedBlocks() {
        assertEquals(2, BuildStateRules.itemCount(state("oak_slab[type=double]")));
        assertEquals(1, BuildStateRules.itemCount(state("oak_slab[type=top]")));
        assertEquals(3, BuildStateRules.itemCount(state("candle[candles=3,lit=false]")));
        assertEquals(7, BuildStateRules.itemCount(state("snow[layers=7]")));
        assertEquals(0, BuildStateRules.itemCount(state("air")));
    }

    @Test
    void firstClickMakesASingleSlabOrOneOfAStack() {
        assertEquals("minecraft:oak_slab[type=bottom,waterlogged=false]",
                BuildStateRules.firstClickState(state("oak_slab[type=double,waterlogged=false]")).format());
        assertEquals("minecraft:sea_pickle[pickles=1]",
                BuildStateRules.firstClickState(state("sea_pickle[pickles=4]")).format());
    }

    @Test
    void neighbourDrivenPropertiesAreIgnored() {
        BlockStateText wanted = state("oak_stairs[facing=east,half=bottom,shape=inner_left,waterlogged=false]");
        assertTrue(BuildStateRules.clickDecidedPropertiesMatch(
                state("oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=true]"), wanted));
        assertFalse(BuildStateRules.clickDecidedPropertiesMatch(
                state("oak_stairs[facing=west,half=bottom,shape=inner_left,waterlogged=false]"), wanted));
        assertFalse(BuildStateRules.clickDecidedPropertiesMatch(state("spruce_stairs[facing=east,half=bottom]"), wanted));
    }

    @Test
    void chestTypeFollowsNeighbours() {
        assertTrue(BuildStateRules.clickDecidedPropertiesMatch(
                state("chest[facing=north,type=single]"), state("chest[facing=north,type=left]")));
    }

    @Test
    void stackClicksUntilTheCountIsReached() {
        BlockStateText wanted = state("candle[candles=3]");
        assertTrue(BuildStateRules.needsAnotherStackClick(state("candle[candles=1]"), wanted));
        assertFalse(BuildStateRules.isComplete(state("candle[candles=2]"), wanted));
        assertTrue(BuildStateRules.isComplete(state("candle[candles=3]"), wanted));
        assertFalse(BuildStateRules.needsAnotherStackClick(state("candle[candles=3]"), wanted));
        BlockStateText slab = state("stone_slab[type=double]");
        assertTrue(BuildStateRules.needsAnotherStackClick(state("stone_slab[type=bottom]"), slab));
        assertFalse(BuildStateRules.isComplete(state("stone_slab[type=bottom]"), slab));
    }
}
