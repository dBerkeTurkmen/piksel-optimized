package com.pikselblok.pikselagent.packets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.PacketDirection;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PacketSessionRecorderTest {
    @TempDir
    Path sessionDirectory;

    private static PacketLogEntry entry(long sequence, String typeId) {
        return new PacketLogEntry(
                sequence, 5L, PacketDirection.INBOUND, "play", typeId, "C", "{\"text\":\"hi\"}", null);
    }

    @Test
    void writesMatchingPacketsAsJsonLines() throws IOException {
        PacketSessionRecorder recorder = new PacketSessionRecorder(() -> sessionDirectory, 100);
        recorder.start("chat test!", new PacketFilter(null, List.of("chat"), List.of()));
        assertThrows(IllegalStateException.class, () -> recorder.start(null, PacketFilter.ALL));
        recorder.offer(entry(1, "minecraft:system_chat"));
        recorder.offer(entry(2, "minecraft:keep_alive"));
        PacketSessionWriter.Status status = recorder.stop();

        assertEquals(1, status.linesWritten());
        assertTrue(status.path().getFileName().toString().endsWith("-chat_test_.jsonl"));
        List<String> lines = Files.readAllLines(status.path(), StandardCharsets.UTF_8);
        JsonObject line = new Gson().fromJson(lines.getFirst(), JsonObject.class);
        assertEquals(1, line.get("seq").getAsLong());
        assertEquals("hi", line.getAsJsonObject("fields").get("text").getAsString());
        assertEquals(1, recorder.listFiles(10).size());
        assertThrows(IllegalStateException.class, recorder::stop);
    }

    @Test
    void sanitizesFileNames() {
        LocalDateTime time = LocalDateTime.of(2026, 12, 13, 14, 5, 6, 7_000_000);
        assertEquals("20261213-140506-007.jsonl", PacketSessionRecorder.fileName(time, null));
        assertEquals("20261213-140506-007-a_b.jsonl", PacketSessionRecorder.fileName(time, "a/b"));
        assertEquals("20261213-140506-007.jsonl", PacketSessionRecorder.fileName(time, "///"));
    }
}
