package com.pikselblok.pikselagent.construction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class BlockStateTextTest {
    @Test
    void addsTheNamespaceAndSortsProperties() {
        BlockStateText state = BlockStateText.parse(" oak_stairs[half=bottom, facing=east] ");
        assertEquals("minecraft:oak_stairs", state.blockId());
        assertEquals(Map.of("facing", "east", "half", "bottom"), state.properties());
        assertEquals("minecraft:oak_stairs[facing=east,half=bottom]", state.format());
    }

    @Test
    void plainIdsAndEmptyBrackets() {
        assertEquals("minecraft:stone", BlockStateText.parse("stone").format());
        assertEquals("mod:thing", BlockStateText.parse("mod:thing[]").format());
    }

    @Test
    void malformedStatesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> BlockStateText.parse("stone[facing=east"));
        assertThrows(IllegalArgumentException.class, () -> BlockStateText.parse("stone[facing]"));
        assertThrows(IllegalArgumentException.class, () -> BlockStateText.parse("[facing=east]"));
    }

    @Test
    void airVariantsAreAir() {
        assertTrue(BlockStateText.parse("air").isAir());
        assertTrue(BlockStateText.parse("minecraft:cave_air").isAir());
        assertFalse(BlockStateText.parse("minecraft:glass").isAir());
    }
}
