package com.pikselblok.pikselagent.packets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.pikselblok.pikselagent.PacketDirection;
import java.util.List;
import org.junit.jupiter.api.Test;

class PacketLogTest {
    private static PacketLogEntry append(PacketLog log, long millis, PacketDirection direction, String typeId) {
        return log.append(millis, direction, "play", typeId, "SomePacket", "{}", null);
    }

    @Test
    void evictsOldestBeyondEntryLimitAndKeepsLifetimeCounts() {
        PacketLog log = new PacketLog(3, 1_000_000);
        for (int index = 0; index < 5; index++) {
            append(log, index, PacketDirection.INBOUND, "minecraft:a");
        }
        List<PacketLogEntry> retained = log.snapshot();
        assertEquals(List.of(3L, 4L, 5L), retained.stream().map(PacketLogEntry::sequence).toList());
        assertEquals(2, log.totals().evictedSinceClear());
        assertEquals(5, log.lifetimeTypeCounts().getFirst().count());
    }

    @Test
    void evictsBeyondFieldCharacterLimit() {
        PacketLog log = new PacketLog(100, 10);
        log.append(0, PacketDirection.INBOUND, "play", "t", "C", "123456", null);
        log.append(1, PacketDirection.INBOUND, "play", "t", "C", "123456", null);
        assertEquals(1, log.snapshot().size());
        assertEquals(6, log.totals().retainedFieldsChars());
    }

    @Test
    void sequencesKeepIncreasingAfterClear() {
        PacketLog log = new PacketLog(10, 1_000);
        append(log, 0, PacketDirection.OUTBOUND, "t");
        log.clear();
        assertEquals(2, append(log, 1, PacketDirection.OUTBOUND, "t").sequence());
        assertEquals(1, log.lifetimeTypeCounts().size());
    }

    @Test
    void findsBySequence() {
        PacketLog log = new PacketLog(10, 1_000);
        append(log, 0, PacketDirection.INBOUND, "a");
        append(log, 1, PacketDirection.INBOUND, "b");
        PacketLogEntry found = log.findBySequence(1);
        assertNotNull(found);
        assertEquals("a", found.typeId());
        assertNull(log.findBySequence(7));
    }
}
