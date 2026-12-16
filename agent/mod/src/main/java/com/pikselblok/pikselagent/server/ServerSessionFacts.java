package com.pikselblok.pikselagent.server;

import com.pikselblok.pikselagent.PacketDirection;
import com.pikselblok.pikselagent.PacketTap;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundResourcePackPopPacket;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.ClientboundTransferPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundServerDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.network.protocol.game.ClientboundSetSimulationDistancePacket;
import net.minecraft.network.protocol.handshake.ClientIntent;
import net.minecraft.network.protocol.handshake.ClientIntentionPacket;
import org.jspecify.annotations.Nullable;

/**
 * What the server told the client that the game does not keep anywhere readable, captured from packets. Cleared when
 * a new login or transfer connection starts (the intention packet), because resource packs arrive before the login
 * packet and must survive until then. The last transfer target is kept across that clear: the transfer packet is
 * received on the connection that is being replaced.
 */
final class ServerSessionFacts {
    record ResourcePackOffer(String url, boolean required, @Nullable String promptText) {}

    static final int UNKNOWN = -1;

    private static final ServerSessionFacts INSTANCE = new ServerSessionFacts();

    private final Map<UUID, ResourcePackOffer> resourcePacksById = new ConcurrentHashMap<>();
    private volatile int maximumPlayersFromLogin = UNKNOWN;
    private volatile int serverViewDistanceChunks = UNKNOWN;
    private volatile int serverSimulationDistanceChunks = UNKNOWN;
    private volatile @Nullable Boolean enforcesSecureChat;
    private volatile @Nullable Boolean onlineMode;
    private volatile @Nullable Boolean reducedDebugInfo;
    private volatile List<String> dimensionsOnServer = List.of();
    private volatile @Nullable String motdFromServerDataPacket;
    private volatile @Nullable String lastTransferTarget;

    private ServerSessionFacts() {}

    static ServerSessionFacts instance() {
        return INSTANCE;
    }

    static void startListening() {
        PacketTap.addListener(INSTANCE::onPacket);
    }

    int maximumPlayersFromLogin() {
        return maximumPlayersFromLogin;
    }

    int serverViewDistanceChunks() {
        return serverViewDistanceChunks;
    }

    int serverSimulationDistanceChunks() {
        return serverSimulationDistanceChunks;
    }

    @Nullable Boolean enforcesSecureChat() {
        return enforcesSecureChat;
    }

    @Nullable Boolean onlineMode() {
        return onlineMode;
    }

    @Nullable Boolean reducedDebugInfo() {
        return reducedDebugInfo;
    }

    List<String> dimensionsOnServer() {
        return dimensionsOnServer;
    }

    @Nullable String motdFromServerDataPacket() {
        return motdFromServerDataPacket;
    }

    @Nullable String lastTransferTarget() {
        return lastTransferTarget;
    }

    List<ResourcePackOffer> resourcePackOffers() {
        return new ArrayList<>(resourcePacksById.values());
    }

    private void onPacket(PacketDirection direction, String phase, Packet<?> packet) {
        if (direction == PacketDirection.OUTBOUND) {
            if (packet instanceof ClientIntentionPacket intention && intention.intention() != ClientIntent.STATUS) {
                clear();
            }
            return;
        }
        switch (packet) {
            case ClientboundLoginPacket login -> recordLogin(login);
            case ClientboundSetChunkCacheRadiusPacket radius -> serverViewDistanceChunks = radius.getRadius();
            case ClientboundSetSimulationDistancePacket simulation ->
                serverSimulationDistanceChunks = simulation.simulationDistance();
            case ClientboundServerDataPacket serverData ->
                motdFromServerDataPacket = PlainText.strip(serverData.motd().getString());
            case ClientboundTransferPacket transfer -> lastTransferTarget = transfer.host() + ":" + transfer.port();
            case ClientboundResourcePackPushPacket push -> resourcePacksById.put(
                    push.id(),
                    new ResourcePackOffer(
                            push.url(),
                            push.required(),
                            push.prompt().map(prompt -> PlainText.strip(prompt.getString())).orElse(null)));
            case ClientboundResourcePackPopPacket pop -> pop.id().ifPresentOrElse(
                    resourcePacksById::remove, resourcePacksById::clear);
            default -> {}
        }
    }

    private void recordLogin(ClientboundLoginPacket login) {
        maximumPlayersFromLogin = login.maxPlayers();
        serverViewDistanceChunks = login.chunkRadius();
        serverSimulationDistanceChunks = login.simulationDistance();
        enforcesSecureChat = login.enforcesSecureChat();
        onlineMode = GameVersionBridge.onlineMode(login);
        reducedDebugInfo = login.reducedDebugInfo();
        dimensionsOnServer = login.levels().stream().map(level -> level.identifier().toString()).sorted().toList();
    }

    private void clear() {
        resourcePacksById.clear();
        maximumPlayersFromLogin = UNKNOWN;
        serverViewDistanceChunks = UNKNOWN;
        serverSimulationDistanceChunks = UNKNOWN;
        enforcesSecureChat = null;
        onlineMode = null;
        reducedDebugInfo = null;
        dimensionsOnServer = List.of();
        motdFromServerDataPacket = null;
    }
}
