package com.pikselblok.pikselagent.packets;

import com.pikselblok.pikselagent.PacketDirection;
import net.minecraft.network.protocol.Packet;
import org.jspecify.annotations.Nullable;

/**
 * One captured packet. {@code fieldsJson} is serialized JSON because a string is far smaller than a Gson tree when
 * thousands are kept. {@code replayablePacket} is kept only for outbound packets: they are small and immutable.
 */
record PacketLogEntry(
        long sequence,
        long epochMillis,
        PacketDirection direction,
        String phase,
        String typeId,
        String className,
        String fieldsJson,
        @Nullable Packet<?> replayablePacket) {}
