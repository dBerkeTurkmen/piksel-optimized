package com.pikselblok.pikselagent.packets;

import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.world.InteractionHand;

/** Packet injection routes; all refuse unless the opt-in property file allows it. */
final class PacketSendRoutes {
    private static final String GATE_NOTE = " Disabled unless ~/.pikselblok/agent-client.properties contains"
            + " allowPacketSend=true (re-read on every call). Anticheats may flag injected packets.";

    private PacketSendRoutes() {}

    static void register(RouteTable table, PacketLog packetLog) {
        table.register("/packets/send/replay",
                "Re-send a captured OUTBOUND play-phase packet, unchanged, by its seq from /packets/query. Old chat"
                        + " signatures, teleport ids or container state ids may make the server reject it."
                        + GATE_NOTE,
                JsonSchema.object().integer("sequence", "seq of an OUTBOUND packet still in the log", true).build(),
                false,
                request -> {
                    if (!request.has("sequence")) {
                        throw new IllegalArgumentException("missing field sequence");
                    }
                    return PacketSender.replay(packetLog, request.optionalLong("sequence", 0));
                });
        table.register("/packets/send/action",
                "Send one hand-built play packet; the client's own state is not changed. PUNCH: the packet the"
                        + " client sends on every attack key press (an arm swing on 26.2 and older; it attacks"
                        + " nothing). PERFORM_RESPAWN: respawn after death. REQUEST_STATS: ask for the statistics"
                        + " screen data. USE_ITEM {hand}: use the held item (eat, throw, bow draw start) with the"
                        + " current rotation, like a right click in the air. SET_CARRIED_ITEM {slot}: tell the server a"
                        + " hotbar slot is selected without changing the client's selection (desyncs; /hotbar is"
                        + " the normal way). PLAYER_COMMAND {playerCommand}: START_SPRINTING, STOP_SPRINTING,"
                        + " START_FALL_FLYING (elytra), STOP_SLEEPING; sneaking is not a player command since 1.21.6"
                        + " (use /key/hold sneak). CLIENT_INFORMATION: resend language, view distance, skin parts and"
                        + " other options. CHAT_COMMAND {command}: an unsigned command without the leading slash;"
                        + " servers with secure chat may reject commands that take signed message arguments."
                        + " Returns {sent: packet type id}." + GATE_NOTE,
                JsonSchema.object()
                        .stringEnum("action", "Which packet to send", true, actionNames())
                        .stringEnum("hand", "USE_ITEM: which hand (default MAIN_HAND)", false, "MAIN_HAND", "OFF_HAND")
                        .integer("slot", "SET_CARRIED_ITEM: hotbar slot 0-8", false)
                        .stringEnum("playerCommand", "PLAYER_COMMAND: which command", false, playerCommandNames())
                        .string("command", "CHAT_COMMAND: command text, leading slash optional, e.g. \"spawn\"", false)
                        .build(),
                false,
                request -> {
                    PacketSender.TypedAction typedAction =
                            parseEnum(PacketSender.TypedAction.class, "action", request.requiredString("action"));
                    return PacketSender.sendTyped(typedAction, parseActionParameters(typedAction, request));
                });
        table.register("/packets/send/raw",
                "Send a raw serverbound play-phase packet: hex of the complete packet body as it is before"
                        + " compression (VarInt packet id, then the payload), e.g. from a proxy capture or a protocol"
                        + " document for this game version. It is written into the network pipeline right after the"
                        + " packet encoder, so compression, length prefix and encryption still apply. Nothing checks"
                        + " the payload: a wrong id or malformed payload gets the client disconnected. Not available in"
                        + " singleplayer. Does not show up in /packets/query. Returns {sentBytes, packetId,"
                        + " packetIdHex}." + GATE_NOTE,
                JsonSchema.object()
                        .string("hex", "Packet body as hex, whitespace ignored, e.g. \"0b 00\" (id 0x0b, payload 00); at most "
                                + RawPacketHex.MAX_BODY_BYTES + " bytes", true)
                        .build(),
                false,
                request -> RawPacketWriter.send(request.requiredString("hex")));
    }

    private static PacketSender.TypedActionParameters parseActionParameters(
            PacketSender.TypedAction action, ApiRequest request) {
        InteractionHand hand = parseEnum(InteractionHand.class, "hand", request.optionalString("hand", "MAIN_HAND"));
        int slot = action == PacketSender.TypedAction.SET_CARRIED_ITEM ? request.requiredInt("slot") : 0;
        if (slot < 0 || slot > 8) {
            throw new IllegalArgumentException("slot must be 0-8");
        }
        PacketSender.PlayerCommand playerCommand = action == PacketSender.TypedAction.PLAYER_COMMAND
                ? parseEnum(PacketSender.PlayerCommand.class, "playerCommand", request.requiredString("playerCommand"))
                : PacketSender.PlayerCommand.STOP_SPRINTING;
        String command = "";
        if (action == PacketSender.TypedAction.CHAT_COMMAND) {
            command = request.requiredString("command").strip();
            if (command.startsWith("/")) {
                command = command.substring(1);
            }
            if (command.isEmpty()) {
                throw new IllegalArgumentException("command is empty");
            }
        }
        return new PacketSender.TypedActionParameters(hand, slot, playerCommand, command);
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> enumClass, String field, String value) {
        String normalized = value.strip().toUpperCase(Locale.ROOT);
        try {
            return Enum.valueOf(enumClass, normalized);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("unknown " + field + " " + value, exception);
        }
    }

    private static String[] actionNames() {
        return Arrays.stream(PacketSender.TypedAction.values()).map(Enum::name).toArray(String[]::new);
    }

    private static String[] playerCommandNames() {
        return Arrays.stream(PacketSender.PlayerCommand.values()).map(Enum::name).toArray(String[]::new);
    }
}
