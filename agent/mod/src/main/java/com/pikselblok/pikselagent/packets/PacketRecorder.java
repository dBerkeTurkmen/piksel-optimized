package com.pikselblok.pikselagent.packets;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.PacketDirection;
import com.pikselblok.pikselagent.PacketTap;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import org.jspecify.annotations.Nullable;

/**
 * The {@link PacketTap} listener: describes each packet once, eagerly, and appends it to the log and the active
 * session. Eager because packet objects may be mutated or pooled after the call; the describer's caps keep the
 * per-packet cost to a few microseconds and a few hundred bytes.
 */
final class PacketRecorder implements PacketTap.Listener {
    static final int MAX_FIELDS_JSON_CHARS = 8_192;
    private static final int TRUNCATED_PREVIEW_CHARS = 2_000;

    private final PacketLog packetLog;
    private final PacketSessionRecorder sessionRecorder;
    private final PacketFieldDescriber describer = new PacketFieldDescriber();

    PacketRecorder(PacketLog packetLog, PacketSessionRecorder sessionRecorder) {
        this.packetLog = packetLog;
        this.sessionRecorder = sessionRecorder;
    }

    @Override
    public void onPacket(PacketDirection direction, String phase, Packet<?> packet) {
        long epochMillis = System.currentTimeMillis();
        @Nullable Packet<?> replayablePacket =
                direction == PacketDirection.OUTBOUND && !(packet instanceof BundlePacket<?>) ? packet : null;
        PacketLogEntry entry = packetLog.append(
                epochMillis,
                direction,
                phase,
                typeIdOf(packet),
                packet.getClass().getSimpleName(),
                fieldsJsonOf(packet),
                replayablePacket);
        sessionRecorder.offer(entry);
    }

    private String fieldsJsonOf(Packet<?> packet) {
        if (packet instanceof BundlePacket<?> bundle) {
            // Its sub-packets are delivered and logged one by one right after; describing them here would double them.
            int subPacketCount = 0;
            for (Packet<?> ignored : bundle.subPackets()) {
                subPacketCount++;
            }
            JsonObject json = new JsonObject();
            json.addProperty("subPacketCount", subPacketCount);
            return json.toString();
        }
        return capFieldsJson(describer.describe(packet).toString());
    }

    static String capFieldsJson(String fieldsJson) {
        if (fieldsJson.length() <= MAX_FIELDS_JSON_CHARS) {
            return fieldsJson;
        }
        JsonObject truncated = new JsonObject();
        truncated.addProperty("truncatedChars", fieldsJson.length());
        truncated.addProperty("preview", fieldsJson.substring(0, TRUNCATED_PREVIEW_CHARS));
        return truncated.toString();
    }

    private static String typeIdOf(Packet<?> packet) {
        try {
            return packet.type().id().toString();
        } catch (RuntimeException failure) {
            return "unknown:" + packet.getClass().getSimpleName();
        }
    }
}
