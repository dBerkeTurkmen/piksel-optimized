package com.pikselblok.pikselagent.packets;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.packets.mixin.ConnectionChannelAccessor;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.HandlerNames;

/**
 * Writes an already-encoded serverbound packet body into the Netty pipeline just below the packet encoder, so the
 * compression, length prefix and encryption handlers between the encoder and the socket still process it.
 */
final class RawPacketWriter {
    private RawPacketWriter() {}

    static JsonObject send(String hex) {
        PacketSendGate.requirePacketSendAllowed(PacketSendGate.defaultPropertiesFile());
        RawPacketHex.ParsedPacket parsed = RawPacketHex.parse(hex);
        ChannelHandlerContext encoderContext = ClientThread.call(RawPacketWriter::playEncoderContext);
        // A context's write starts at the next outbound handler towards the socket, i.e. right after the encoder.
        encoderContext.writeAndFlush(Unpooled.wrappedBuffer(parsed.body()));
        JsonObject json = new JsonObject();
        json.addProperty("sentBytes", parsed.body().length);
        json.addProperty("packetId", parsed.packetId());
        json.addProperty("packetIdHex", "0x" + Integer.toHexString(parsed.packetId()));
        json.addProperty("note", "raw packets bypass Connection.send, so they do not appear in /packets/query;"
                + " a malformed body makes the server disconnect the client");
        return json;
    }

    private static ChannelHandlerContext playEncoderContext() {
        ClientPacketListener listener = Minecraft.getInstance().getConnection();
        if (listener == null) {
            throw new IllegalStateException("not connected to a server");
        }
        Connection connection = listener.getConnection();
        if (!connection.isConnected() || connection.getPacketListener().protocol() != ConnectionProtocol.PLAY) {
            throw new IllegalStateException("the connection is not in the play phase");
        }
        if (connection.isMemoryConnection()) {
            throw new IllegalStateException("singleplayer uses an in-memory connection without an encoder;"
                    + " raw packets need a network server");
        }
        Channel channel = ((ConnectionChannelAccessor) connection).pikselblok$channel();
        ChannelHandlerContext encoderContext = channel.pipeline().context(HandlerNames.ENCODER);
        if (encoderContext == null) {
            throw new IllegalStateException("the connection pipeline has no " + HandlerNames.ENCODER
                    + " handler; handlers: " + channel.pipeline().names());
        }
        return encoderContext;
    }
}
