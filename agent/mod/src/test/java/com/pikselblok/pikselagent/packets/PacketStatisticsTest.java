package com.pikselblok.pikselagent.packets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pikselblok.pikselagent.PacketDirection;
import java.util.List;
import org.junit.jupiter.api.Test;

class PacketStatisticsTest {
    private static PacketLogEntry entry(long sequence, long millis, PacketDirection direction, String typeId) {
        return new PacketLogEntry(sequence, millis, direction, "play", typeId, "C", "{}", null);
    }

    private final List<PacketLogEntry> entries = List.of(
            entry(1, 1_000, PacketDirection.INBOUND, "a"),
            entry(2, 6_000, PacketDirection.INBOUND, "a"),
            entry(3, 7_000, PacketDirection.INBOUND, "a"),
            entry(4, 8_000, PacketDirection.OUTBOUND, "b"));

    @Test
    void countsOnlyInsideWindowAndRatesOverWindow() {
        PacketStatistics.WindowStatistics statistics = PacketStatistics.compute(entries, false, 10_000, 5_000);
        assertEquals(3, statistics.totalCount());
        assertEquals(2, statistics.inboundCount());
        assertEquals(1, statistics.outboundCount());
        assertTrue(statistics.windowFullyCovered());
        assertEquals("a", statistics.types().getFirst().typeId());
        assertEquals(2, statistics.types().getFirst().count());
        assertEquals(0.4, statistics.types().getFirst().perSecond());
    }

    @Test
    void shrinksCoverageWhenLogEvictedOlderPackets() {
        PacketStatistics.WindowStatistics statistics =
                PacketStatistics.compute(entries.subList(1, 4), true, 10_000, 60_000);
        assertFalse(statistics.windowFullyCovered());
        assertEquals(4.0, statistics.coveredSeconds());
        assertEquals(0.75, statistics.totalPerSecond());
    }
}
