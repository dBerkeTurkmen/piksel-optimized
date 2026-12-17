package com.pikselblok.pikselagent.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SoundLogTest {
    private static void add(SoundLog log, String category, double distance) {
        log.add(sequence -> new HeardSound(sequence, 0, "minecraft:test", category, 0, 0, 0, false, distance, 0,
                "front", 0, 1, 1, 16, false, null));
    }

    private static List<Long> sequences(SoundLog.ReadResult result) {
        return result.sounds().stream().map(HeardSound::sequence).toList();
    }

    @Test
    void filtersByRadiusAndCategoryAndEvictsOldest() {
        SoundLog log = new SoundLog(3);
        add(log, "hostile", 5);
        add(log, "player", 1);
        add(log, "hostile", 30);
        add(log, "hostile", 8);
        assertEquals(List.of(2L, 3L, 4L), sequences(log.read(0, -1, Set.of(), 10)));
        assertEquals(List.of(4L), sequences(log.read(0, 10, Set.of("hostile"), 10)));
        SoundLog.ReadResult limited = log.read(0, -1, Set.of(), 1);
        assertEquals(List.of(2L), sequences(limited));
        assertEquals(2L, limited.nextSequence());
        assertEquals(2L, limited.oldestSequence());
        assertEquals(4L, log.read(3, 10, Set.of("player"), 10).nextSequence());
    }
}
