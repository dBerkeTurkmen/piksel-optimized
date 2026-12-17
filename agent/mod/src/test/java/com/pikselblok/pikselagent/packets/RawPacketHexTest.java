package com.pikselblok.pikselagent.packets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RawPacketHexTest {
    @Test
    void parsesSingleByteIdAndPayloadIgnoringWhitespaceAndPrefix() {
        RawPacketHex.ParsedPacket parsed = RawPacketHex.parse("0x0b 00\n FF");
        assertArrayEquals(new byte[] {0x0b, 0x00, (byte) 0xFF}, parsed.body());
        assertEquals(0x0b, parsed.packetId());
        assertEquals(1, parsed.packetIdBytes());
    }

    @Test
    void parsesMultiByteVarIntId() {
        RawPacketHex.ParsedPacket parsed = RawPacketHex.parse("ac02");
        assertEquals(300, parsed.packetId());
        assertEquals(2, parsed.packetIdBytes());
        assertEquals(0, RawPacketHex.parse("00").packetId());
    }

    @Test
    void rejectsMalformedHex() {
        assertMessage("", "empty");
        assertMessage("   ", "empty");
        assertMessage("abc", "even");
        assertMessage("0g", "hex digit");
        assertMessage("80", "cut off");
        assertMessage("ffffffff7f", "negative");
        assertMessage("ffffffffff01", "longer");
    }

    @Test
    void rejectsBodiesAboveFrameLimit() {
        String tooLong = "00".repeat(RawPacketHex.MAX_BODY_BYTES + 1);
        assertMessage(tooLong, "frame limit");
    }

    private static void assertMessage(String hex, String expectedFragment) {
        IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class, () -> RawPacketHex.parse(hex));
        assertTrue(exception.getMessage().contains(expectedFragment), exception.getMessage());
    }
}
