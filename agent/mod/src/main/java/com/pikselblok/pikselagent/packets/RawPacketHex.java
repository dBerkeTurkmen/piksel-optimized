package com.pikselblok.pikselagent.packets;

/** Parses and checks the hex body of a raw serverbound packet: a VarInt packet id followed by the payload. */
final class RawPacketHex {
    /** The largest body a 3-byte VarInt frame length can carry, the vanilla frame limit. */
    static final int MAX_BODY_BYTES = (1 << 21) - 1;
    private static final int MAX_VAR_INT_BYTES = 5;

    record ParsedPacket(byte[] body, int packetId, int packetIdBytes) {}

    private RawPacketHex() {}

    /** Whitespace is ignored; an optional 0x prefix is accepted. Throws IllegalArgumentException with the reason. */
    static ParsedPacket parse(String hex) {
        String digits = hex.replaceAll("\\s+", "");
        if (digits.startsWith("0x") || digits.startsWith("0X")) {
            digits = digits.substring(2);
        }
        if (digits.isEmpty()) {
            throw new IllegalArgumentException("hex is empty");
        }
        if (digits.length() % 2 != 0) {
            throw new IllegalArgumentException("hex must have an even number of digits, got " + digits.length());
        }
        if (digits.length() / 2 > MAX_BODY_BYTES) {
            throw new IllegalArgumentException("packet body is " + digits.length() / 2 + " bytes, above the "
                    + MAX_BODY_BYTES + "-byte frame limit");
        }
        byte[] body = new byte[digits.length() / 2];
        for (int index = 0; index < body.length; index++) {
            int high = Character.digit(digits.charAt(index * 2), 16);
            int low = Character.digit(digits.charAt(index * 2 + 1), 16);
            if (high < 0 || low < 0) {
                throw new IllegalArgumentException("not a hex digit near position " + index * 2 + ": "
                        + digits.substring(index * 2, index * 2 + 2));
            }
            body[index] = (byte) ((high << 4) | low);
        }
        int packetId = 0;
        for (int index = 0; index < MAX_VAR_INT_BYTES; index++) {
            if (index == body.length) {
                throw new IllegalArgumentException("the packet id VarInt is cut off: the body ends inside it");
            }
            int current = body[index] & 0xFF;
            packetId |= (current & 0x7F) << (7 * index);
            if ((current & 0x80) == 0) {
                if (packetId < 0) {
                    throw new IllegalArgumentException("packet id is negative: " + packetId);
                }
                return new ParsedPacket(body, packetId, index + 1);
            }
        }
        throw new IllegalArgumentException("the packet id VarInt is longer than " + MAX_VAR_INT_BYTES + " bytes");
    }
}
