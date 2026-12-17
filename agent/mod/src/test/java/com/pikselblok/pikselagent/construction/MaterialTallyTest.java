package com.pikselblok.pikselagent.construction;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MaterialTallyTest {
    @Test
    void mostMissingFirst() {
        List<MaterialTally.Line> lines = MaterialTally.tally(
                Map.of("minecraft:oak_planks", 20, "minecraft:torch", 2, "minecraft:glass", 5),
                Map.of("minecraft:oak_planks", 64, "minecraft:glass", 1),
                false);
        assertEquals(List.of(
                new MaterialTally.Line("minecraft:glass", 5, 1, 4),
                new MaterialTally.Line("minecraft:torch", 2, 0, 2),
                new MaterialTally.Line("minecraft:oak_planks", 20, 64, 0)), lines);
        assertEquals(2, MaterialTally.missingOnly(lines).size());
    }

    @Test
    void creativeMissesNothing() {
        List<MaterialTally.Line> lines = MaterialTally.tally(Map.of("minecraft:torch", 2), Map.of(), true);
        assertEquals(List.of(new MaterialTally.Line("minecraft:torch", 2, 0, 0)), lines);
    }
}
