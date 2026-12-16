package com.pikselblok.pikselagent.packets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PacketSendGateTest {
    @TempDir
    Path directory;

    @Test
    void allowsOnlyWhenPropertyIsTrue() throws IOException {
        Path file = directory.resolve("agent-client.properties");
        assertFalse(PacketSendGate.isPacketSendAllowed(file));
        IllegalStateException refusal =
                assertThrows(IllegalStateException.class, () -> PacketSendGate.requirePacketSendAllowed(file));
        assertTrue(refusal.getMessage().contains("allowPacketSend=true"));
        assertTrue(refusal.getMessage().contains("anticheat"));

        Files.writeString(file, "allowPacketSend=false\n");
        assertFalse(PacketSendGate.isPacketSendAllowed(file));
        Files.writeString(file, "# opt in\nallowPacketSend = TRUE \n");
        assertTrue(PacketSendGate.isPacketSendAllowed(file));
    }
}
