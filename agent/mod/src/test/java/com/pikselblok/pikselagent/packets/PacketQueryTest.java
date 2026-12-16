package com.pikselblok.pikselagent.packets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pikselblok.pikselagent.PacketDirection;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PacketQueryTest {
    private static List<PacketLogEntry> entries() {
        List<PacketLogEntry> entries = new ArrayList<>();
        String[] types = {"minecraft:system_chat", "minecraft:move_entity_pos", "minecraft:keep_alive"};
        for (int index = 1; index <= 9; index++) {
            PacketDirection direction = index % 2 == 0 ? PacketDirection.OUTBOUND : PacketDirection.INBOUND;
            entries.add(new PacketLogEntry(
                    index, index * 1000L, direction, "play", types[index % 3], "Class" + index, "{}", null));
        }
        return entries;
    }

    private static List<Long> sequences(PacketQuery.Result result) {
        return result.entries().stream().map(PacketLogEntry::sequence).toList();
    }

    @Test
    void returnsNewestMatchesOldestFirst() {
        PacketQuery.Result result = new PacketQuery(PacketFilter.ALL, 0, 0, 3).select(entries());
        assertEquals(List.of(7L, 8L, 9L), sequences(result));
        assertEquals(9, result.matchedTotal());
    }

    @Test
    void pagesForwardAfterSequence() {
        PacketQuery.Result result = new PacketQuery(PacketFilter.ALL, 4, 0, 2).select(entries());
        assertEquals(List.of(5L, 6L), sequences(result));
        assertEquals(5, result.matchedTotal());
    }

    @Test
    void filtersByDirectionTypeAndTime() {
        PacketFilter inboundChat = new PacketFilter(PacketDirection.INBOUND, List.of("SYSTEM_CHAT"), List.of());
        assertEquals(List.of(3L, 9L), sequences(new PacketQuery(inboundChat, 0, 0, 10).select(entries())));

        PacketFilter withoutMoves = new PacketFilter(null, List.of(), List.of("move_entity", "keep_alive"));
        assertEquals(List.of(3L, 6L, 9L), sequences(new PacketQuery(withoutMoves, 0, 0, 10).select(entries())));

        PacketFilter byClassName = new PacketFilter(null, List.of("class5"), List.of());
        assertEquals(List.of(5L), sequences(new PacketQuery(byClassName, 0, 0, 10).select(entries())));

        assertEquals(List.of(8L, 9L), sequences(new PacketQuery(PacketFilter.ALL, 0, 8000, 10).select(entries())));
    }
}
