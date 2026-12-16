package com.pikselblok.pikselagent.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pikselblok.pikselagent.inventory.MoveClickPlan.SlotClick;
import java.util.List;
import org.junit.jupiter.api.Test;

class MoveClickPlanTest {
    @Test
    void wholeStackIsPickUpThenPlace() {
        assertEquals(
                List.of(new SlotClick(10, 0), new SlotClick(40, 0)),
                MoveClickPlan.plan(10, 40, 32, 32));
    }

    @Test
    void partialMovePlacesOneItemPerSecondaryClick() {
        assertEquals(
                List.of(new SlotClick(10, 0), new SlotClick(40, 1), new SlotClick(40, 1), new SlotClick(40, 1)),
                MoveClickPlan.plan(10, 40, 32, 3));
    }

    @Test
    void rejectsBadCountsAndSameSlot() {
        assertThrows(IllegalArgumentException.class, () -> MoveClickPlan.plan(1, 2, 8, 0));
        assertThrows(IllegalArgumentException.class, () -> MoveClickPlan.plan(1, 2, 8, 9));
        assertThrows(IllegalArgumentException.class, () -> MoveClickPlan.plan(2, 2, 8, 8));
    }
}
