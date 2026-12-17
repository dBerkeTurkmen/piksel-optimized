package com.pikselblok.pikselagent.construction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pikselblok.pikselagent.construction.BuildOrder.Cell;
import com.pikselblok.pikselagent.construction.BuildOrder.Kind;
import java.util.List;
import org.junit.jupiter.api.Test;

class BuildOrderTest {
    private static final BuildOrder.SolidWorld FLAT_GROUND_AT_Y0 = (x, y, z) -> y <= 0;

    @Test
    void layersGoBottomUpAndAttachedBlocksLast() {
        List<Cell> cells = List.of(
                new Cell(0, 2, 0, Kind.STRUCTURAL),
                new Cell(1, 1, 0, Kind.ATTACHED),
                new Cell(0, 1, 0, Kind.STRUCTURAL));
        assertEquals(List.of(2, 0, 1), BuildOrder.order(cells, FLAT_GROUND_AT_Y0));
    }

    @Test
    void aLayerGrowsOutwardFromSupportedCells() {
        // A bridge at y=3 over air: only x=0 touches the pillar at 0,2,0; the rest must follow in a chain.
        BuildOrder.SolidWorld pillar = (x, y, z) -> x == 0 && z == 0 && y == 2;
        List<Cell> cells = List.of(
                new Cell(3, 3, 0, Kind.STRUCTURAL),
                new Cell(1, 3, 0, Kind.STRUCTURAL),
                new Cell(2, 3, 0, Kind.STRUCTURAL),
                new Cell(0, 3, 0, Kind.STRUCTURAL));
        assertEquals(List.of(3, 1, 2, 0), BuildOrder.order(cells, pillar));
    }

    @Test
    void gravityBlocksWaitForTheCellBelow() {
        List<Cell> cells = List.of(
                new Cell(5, 1, 5, Kind.GRAVITY),
                new Cell(0, 1, 0, Kind.STRUCTURAL),
                new Cell(5, 2, 5, Kind.GRAVITY));
        List<Integer> order = BuildOrder.order(cells, FLAT_GROUND_AT_Y0);
        assertTrue(order.indexOf(0) < order.indexOf(2));
        assertEquals(3, order.size());
    }

    @Test
    void floatingCellsStillAppearOnce() {
        List<Cell> cells = List.of(new Cell(9, 9, 9, Kind.STRUCTURAL), new Cell(9, 9, 10, Kind.STRUCTURAL));
        assertEquals(List.of(0, 1), BuildOrder.order(cells, FLAT_GROUND_AT_Y0));
    }
}
