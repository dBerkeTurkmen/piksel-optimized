package com.pikselblok.pikselagent.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class NearestCollectorTest {
    @Test
    void keepsTheNearestEntriesInAscendingOrder() {
        NearestCollector<String> collector = new NearestCollector<>(3);
        collector.offer(25, "e");
        collector.offer(1, "a");
        collector.offer(16, "d");
        collector.offer(4, "b");
        collector.offer(9, "c");

        assertEquals(List.of("a", "b", "c"), collector.nearestFirst());
        assertTrue(collector.droppedAny());
    }

    @Test
    void acceptanceLimitIsInfiniteUntilFullThenTheWorstKept() {
        NearestCollector<String> collector = new NearestCollector<>(2);
        collector.offer(10, "a");
        assertEquals(Double.POSITIVE_INFINITY, collector.acceptanceLimitSquared());
        collector.offer(20, "b");
        assertEquals(20, collector.acceptanceLimitSquared());
        collector.offer(5, "c");
        assertEquals(10, collector.acceptanceLimitSquared());
    }

    @Test
    void reportsNothingDroppedWhenEverythingFits() {
        NearestCollector<String> collector = new NearestCollector<>(5);
        collector.offer(1, "a");
        assertFalse(collector.droppedAny());
    }

    @Test
    void rejectsNonPositiveLimit() {
        assertThrows(IllegalArgumentException.class, () -> new NearestCollector<String>(0));
    }
}
