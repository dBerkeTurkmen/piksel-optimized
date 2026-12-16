package com.pikselblok.pikselagent.events;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Cross-packet memory needed to name players and spot changes; touched from Netty and client threads. */
final class PacketEventState {
    private static final String NO_REASON = "no reason received (connection closed or lost)";

    final Map<UUID, String> playerNamesByUuid = new ConcurrentHashMap<>();
    final Map<Integer, UUID> playerEntityUuidsById = new ConcurrentHashMap<>();
    final AtomicReference<String> dimension = new AtomicReference<>("unknown");
    final AtomicInteger experienceLevel = new AtomicInteger(0);
    private final AtomicReference<String> disconnectReason = new AtomicReference<>(NO_REASON);

    // Names survive reconnects: after a proxy server switch the old tab entries are removed only after the new login.
    void startNewConnection(String currentDimension) {
        playerEntityUuidsById.clear();
        experienceLevel.set(0);
        dimension.set(currentDimension);
        disconnectReason.set(NO_REASON);
    }

    void rememberDisconnectReason(String reason) {
        disconnectReason.set(reason);
    }

    String takeDisconnectReason() {
        return disconnectReason.getAndSet(NO_REASON);
    }

    String nameOf(UUID uuid) {
        return playerNamesByUuid.getOrDefault(uuid, uuid.toString());
    }
}
