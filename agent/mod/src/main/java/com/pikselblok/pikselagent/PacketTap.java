package com.pikselblok.pikselagent;

import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;

/**
 * Fan-out of every packet on the client's connections (play, configuration, login and server-list status pings).
 * Fed by {@code ConnectionMixin}. Bundles are delivered as the bundle and then as each sub-packet.
 */
public final class PacketTap {
    /**
     * Called on a Netty thread for inbound packets and on whatever thread sends for outbound ones: never touch game
     * state here, copy what you need and return fast. Packet objects may be mutable; read them, do not keep them past
     * the call unless they are immutable records. {@code phase} is the connection's protocol id ("handshake",
     * "status", "login", "configuration", "play"), or "unknown" before the connection has a listener.
     */
    @FunctionalInterface
    public interface Listener {
        void onPacket(PacketDirection direction, String phase, Packet<?> packet);
    }

    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();

    private PacketTap() {}

    public static void addListener(Listener listener) {
        LISTENERS.add(listener);
    }

    public static void dispatch(PacketDirection direction, String phase, Packet<?> packet) {
        deliver(direction, phase, packet);
        if (packet instanceof BundlePacket<?> bundle) {
            for (Packet<?> subPacket : bundle.subPackets()) {
                deliver(direction, phase, subPacket);
            }
        }
    }

    private static void deliver(PacketDirection direction, String phase, Packet<?> packet) {
        for (Listener listener : LISTENERS) {
            try {
                listener.onPacket(direction, phase, packet);
            } catch (RuntimeException exception) {
                // A broken listener must never break the connection.
                AgentClientMod.LOGGER.warn("packet listener failed on {}", packet.getClass().getSimpleName(), exception);
            }
        }
    }
}
