package com.pikselblok.pikselagent.events;

import com.google.gson.JsonObject;
import java.util.Optional;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

/** Events from Fabric callbacks, all fired on the client thread. */
final class ClientEventSource {
    private static final int HEALTH_QUIET_TICKS = 5;

    private final EventLog log;
    private final PacketEventState packetState;
    private final HealthDebouncer healthDebouncer = new HealthDebouncer(HEALTH_QUIET_TICKS);

    ClientEventSource(EventLog log, PacketEventState packetState) {
        this.log = log;
        this.packetState = packetState;
    }

    void register() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) ->
                log.add(overlay ? EventTypes.ACTION_BAR : EventTypes.SYSTEM_MESSAGE, textPayload(message.getString())));
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, chatType, receivedAt) ->
                log.add(EventTypes.CHAT, textPayload(message.getString())));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> onJoin(client));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> onDisconnect());
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onJoin(Minecraft client) {
        ServerData server = client.getCurrentServer();
        String dimension = client.level == null ? "unknown" : client.level.dimension().identifier().toString();
        packetState.startNewConnection(dimension);
        healthDebouncer.reset();
        JsonObject payload = new JsonObject();
        payload.addProperty("address", server == null ? "singleplayer" : server.ip);
        payload.addProperty("dimension", dimension);
        log.add(EventTypes.JOINED, payload);
    }

    private void onDisconnect() {
        healthDebouncer.reset();
        JsonObject payload = new JsonObject();
        payload.addProperty("reason", packetState.takeDisconnectReason());
        log.add(EventTypes.DISCONNECTED, payload);
    }

    private void onTick(Minecraft client) {
        if (client.player == null) {
            healthDebouncer.reset();
            return;
        }
        Optional<HealthDebouncer.HealthChange> change = healthDebouncer.observe(client.player.getHealth());
        change.ifPresent(healthChange -> {
            JsonObject payload = new JsonObject();
            payload.addProperty("from", healthChange.from());
            payload.addProperty("to", healthChange.to());
            payload.addProperty("delta", healthChange.to() - healthChange.from());
            log.add(EventTypes.HEALTH_CHANGE, payload);
        });
    }

    static JsonObject textPayload(String text) {
        JsonObject payload = new JsonObject();
        payload.addProperty("text", text);
        return payload;
    }
}
