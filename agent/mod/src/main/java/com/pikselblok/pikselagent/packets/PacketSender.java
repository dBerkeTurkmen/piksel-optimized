package com.pikselblok.pikselagent.packets;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.PacketDirection;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;

/** Sends packets on the play connection, from the client thread, after the opt-in gate allows it. */
final class PacketSender {
    enum TypedAction {
        PUNCH,
        PERFORM_RESPAWN,
        REQUEST_STATS
    }

    private PacketSender() {}

    static JsonObject replay(PacketLog packetLog, long sequence) {
        PacketSendGate.requirePacketSendAllowed(PacketSendGate.defaultPropertiesFile());
        PacketLogEntry entry = packetLog.findBySequence(sequence);
        if (entry == null) {
            throw new IllegalArgumentException(
                    "no packet with sequence " + sequence + " in the log (evicted, cleared or never captured)");
        }
        Packet<?> packet = entry.replayablePacket();
        if (entry.direction() != PacketDirection.OUTBOUND || packet == null) {
            throw new IllegalArgumentException("sequence " + sequence + " is " + entry.direction() + " "
                    + entry.typeId() + "; only outbound (non-bundle) packets can be replayed");
        }
        String packageName = packet.getClass().getPackageName();
        if (!packageName.equals("net.minecraft.network.protocol.game")
                && !packageName.equals("net.minecraft.network.protocol.common")) {
            throw new IllegalArgumentException("sequence " + sequence + " is a " + entry.phase()
                    + "-phase packet; only play-phase packets can be replayed");
        }
        ClientThread.call(() -> sendOnPlayConnection(packet));
        return sentResult(entry.typeId());
    }

    static JsonObject sendTyped(TypedAction action) {
        PacketSendGate.requirePacketSendAllowed(PacketSendGate.defaultPropertiesFile());
        Packet<?> packet = switch (action) {
            case PUNCH -> GameVersionBridge.punchPacket();
            case PERFORM_RESPAWN -> new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN);
            case REQUEST_STATS -> new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.REQUEST_STATS);
        };
        ClientThread.call(() -> sendOnPlayConnection(packet));
        return sentResult(packet.type().id().toString());
    }

    private static Void sendOnPlayConnection(Packet<?> packet) {
        ClientPacketListener listener = Minecraft.getInstance().getConnection();
        if (listener == null) {
            throw new IllegalStateException("not connected to a server");
        }
        Connection connection = listener.getConnection();
        if (!connection.isConnected() || connection.getPacketListener().protocol() != ConnectionProtocol.PLAY) {
            throw new IllegalStateException("the connection is not in the play phase");
        }
        listener.send(packet);
        return null;
    }

    private static JsonObject sentResult(String typeId) {
        JsonObject json = new JsonObject();
        json.addProperty("sent", typeId);
        json.addProperty("note", "the sent packet appears in /packets/query as a new OUTBOUND entry");
        return json;
    }
}
