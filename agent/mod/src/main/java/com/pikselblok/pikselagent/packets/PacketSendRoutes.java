package com.pikselblok.pikselagent.packets;

import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.util.Locale;

/** Packet injection routes; both refuse unless the opt-in property file allows it. */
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
                "Send one small hand-built packet. PUNCH: the packet the vanilla 26.3 client sends on every attack"
                        + " key press (arm swing); it attacks nothing by itself. PERFORM_RESPAWN: respawn after death."
                        + " REQUEST_STATS: ask the server for the statistics screen data." + GATE_NOTE,
                JsonSchema.object()
                        .stringEnum("action", "Which packet to send", true, "PUNCH", "PERFORM_RESPAWN", "REQUEST_STATS")
                        .build(),
                false,
                request -> {
                    String action = request.requiredString("action").strip().toUpperCase(Locale.ROOT);
                    PacketSender.TypedAction typedAction;
                    try {
                        typedAction = PacketSender.TypedAction.valueOf(action);
                    } catch (IllegalArgumentException exception) {
                        throw new IllegalArgumentException("unknown action " + action, exception);
                    }
                    return PacketSender.sendTyped(typedAction);
                });
    }
}
