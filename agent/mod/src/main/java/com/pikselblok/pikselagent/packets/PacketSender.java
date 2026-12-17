package com.pikselblok.pikselagent.packets;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.PacketDirection;
import com.pikselblok.pikselagent.packets.mixin.ClientLevelPredictionAccessor;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;

/** Sends packets on the play connection, from the client thread, after the opt-in gate allows it. */
final class PacketSender {
    enum TypedAction {
        PUNCH,
        PERFORM_RESPAWN,
        REQUEST_STATS,
        USE_ITEM,
        SET_CARRIED_ITEM,
        PLAYER_COMMAND,
        CLIENT_INFORMATION,
        CHAT_COMMAND
    }

    /** Only the subset of ServerboundPlayerCommandPacket.Action that makes sense to send by hand. */
    enum PlayerCommand {
        START_SPRINTING(ServerboundPlayerCommandPacket.Action.START_SPRINTING),
        STOP_SPRINTING(ServerboundPlayerCommandPacket.Action.STOP_SPRINTING),
        START_FALL_FLYING(ServerboundPlayerCommandPacket.Action.START_FALL_FLYING),
        STOP_SLEEPING(ServerboundPlayerCommandPacket.Action.STOP_SLEEPING);

        final ServerboundPlayerCommandPacket.Action action;

        PlayerCommand(ServerboundPlayerCommandPacket.Action action) {
            this.action = action;
        }
    }

    /** Fields an action may need; each action reads only its own. */
    record TypedActionParameters(InteractionHand hand, int slot, PlayerCommand playerCommand, String command) {}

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

    static JsonObject sendTyped(TypedAction action, TypedActionParameters parameters) {
        PacketSendGate.requirePacketSendAllowed(PacketSendGate.defaultPropertiesFile());
        String typeId = ClientThread.call(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            return switch (action) {
                case PUNCH -> sendOnPlayConnection(GameVersionBridge.punchPacket());
                case PERFORM_RESPAWN -> sendOnPlayConnection(
                        new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
                case REQUEST_STATS -> sendOnPlayConnection(
                        new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.REQUEST_STATS));
                case USE_ITEM -> sendUseItem(minecraft, parameters.hand());
                case SET_CARRIED_ITEM -> sendOnPlayConnection(new ServerboundSetCarriedItemPacket(parameters.slot()));
                case PLAYER_COMMAND -> sendOnPlayConnection(new ServerboundPlayerCommandPacket(
                        requirePlayer(minecraft), parameters.playerCommand().action));
                case CLIENT_INFORMATION -> sendOnPlayConnection(
                        new ServerboundClientInformationPacket(minecraft.options.buildPlayerInformation()));
                case CHAT_COMMAND -> sendOnPlayConnection(new ServerboundChatCommandPacket(parameters.command()));
            };
        });
        return sentResult(typeId);
    }

    // Mirrors MultiPlayerGameMode.startPrediction: the server acknowledges the sequence, so it must be a real one.
    private static String sendUseItem(Minecraft minecraft, InteractionHand hand) {
        LocalPlayer player = requirePlayer(minecraft);
        ClientLevel level = minecraft.level;
        if (level == null) {
            throw new IllegalStateException("no world loaded");
        }
        BlockStatePredictionHandler predictionHandler =
                ((ClientLevelPredictionAccessor) level).pikselblok$blockStatePredictionHandler();
        try (BlockStatePredictionHandler prediction = predictionHandler.startPredicting()) {
            return sendOnPlayConnection(new ServerboundUseItemPacket(
                    hand, prediction.currentSequence(), player.getYRot(), player.getXRot()));
        }
    }

    private static LocalPlayer requirePlayer(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            throw new IllegalStateException("no player: join a world first");
        }
        return player;
    }

    /** Returns the packet type id. */
    private static String sendOnPlayConnection(Packet<?> packet) {
        ClientPacketListener listener = Minecraft.getInstance().getConnection();
        if (listener == null) {
            throw new IllegalStateException("not connected to a server");
        }
        Connection connection = listener.getConnection();
        if (!connection.isConnected() || connection.getPacketListener().protocol() != ConnectionProtocol.PLAY) {
            throw new IllegalStateException("the connection is not in the play phase");
        }
        listener.send(packet);
        return packet.type().id().toString();
    }

    private static JsonObject sentResult(String typeId) {
        JsonObject json = new JsonObject();
        json.addProperty("sent", typeId);
        json.addProperty("note", "the sent packet appears in /packets/query as a new OUTBOUND entry");
        return json;
    }
}
