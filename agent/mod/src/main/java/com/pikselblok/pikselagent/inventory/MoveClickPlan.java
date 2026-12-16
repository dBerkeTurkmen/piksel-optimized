package com.pikselblok.pikselagent.inventory;

import java.util.ArrayList;
import java.util.List;

/** The container clicks that move items between two menu slots, as plain data so the plan is testable. */
public final class MoveClickPlan {
    public static final int BUTTON_PRIMARY = 0;
    public static final int BUTTON_SECONDARY = 1;

    public record SlotClick(int menuSlot, int button) {}

    private MoveClickPlan() {}

    /**
     * Picks the source stack up, then puts all of it into the destination (one primary click) or, for a partial move,
     * drops one item per secondary click. The caller returns whatever is left on the cursor to the source.
     */
    public static List<SlotClick> plan(int sourceSlot, int destinationSlot, int sourceCount, int requestedCount) {
        if (sourceSlot == destinationSlot) {
            throw new IllegalArgumentException("source and destination are the same slot " + sourceSlot);
        }
        if (requestedCount < 1 || requestedCount > sourceCount) {
            throw new IllegalArgumentException(
                    "count " + requestedCount + " must be between 1 and the stack size " + sourceCount);
        }
        List<SlotClick> clicks = new ArrayList<>();
        clicks.add(new SlotClick(sourceSlot, BUTTON_PRIMARY));
        if (requestedCount == sourceCount) {
            clicks.add(new SlotClick(destinationSlot, BUTTON_PRIMARY));
        } else {
            for (int placed = 0; placed < requestedCount; placed++) {
                clicks.add(new SlotClick(destinationSlot, BUTTON_SECONDARY));
            }
        }
        return clicks;
    }
}
