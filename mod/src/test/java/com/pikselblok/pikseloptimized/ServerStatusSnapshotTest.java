package com.pikselblok.pikseloptimized;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ServerStatusSnapshotTest {
    private static ServerStatusSnapshot pingedAt(long millis) {
        return new ServerStatusSnapshot(millis, true, "\"motd\"", true, 5, 100, "1.21.11", 774, 40);
    }

    @Test
    void laterPingWinsWhicheverMapItIsIn() {
        Map<String, ServerStatusSnapshot> disk = Map.of("a", pingedAt(200), "b", pingedAt(100), "c", pingedAt(50));
        Map<String, ServerStatusSnapshot> memory = Map.of("a", pingedAt(150), "b", pingedAt(300), "d", pingedAt(10));

        Map<String, ServerStatusSnapshot> merged = ServerStatusSnapshot.newestPerKey(disk, memory);

        assertEquals(
                Map.of("a", pingedAt(200), "b", pingedAt(300), "c", pingedAt(50), "d", pingedAt(10)), merged);
    }

    @Test
    void snapshotsOlderThanTheCutoffAreDropped() {
        Map<String, ServerStatusSnapshot> snapshots = Map.of("old", pingedAt(99), "edge", pingedAt(100), "new", pingedAt(500));

        assertEquals(
                Map.of("edge", pingedAt(100), "new", pingedAt(500)), ServerStatusSnapshot.pingedSince(snapshots, 100));
    }
}
