package com.pikselblok.pikselagent.mixin;

import com.pikselblok.pikselagent.PacketDirection;
import com.pikselblok.pikselagent.PacketTap;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Phases come from the connection, not the packet class: on obfuscated versions (1.21.11) class and package names
// are intermediary names.
@Mixin(Connection.class)
abstract class ConnectionMixin {
    // The client switches its listener before sending login_acknowledged and finish_configuration, so the outbound
    // phase follows setupOutboundProtocol, which the client calls right after sending each of them.
    @Unique
    private volatile String pikselblok$outboundPhase = "handshake";

    @Inject(
            method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"))
    private void pikselblok$tapInbound(ChannelHandlerContext context, Packet<?> packet, CallbackInfo callbackInfo) {
        if (isClientSide()) {
            PacketListener packetListener = ((Connection) (Object) this).getPacketListener();
            String phase = packetListener == null ? "unknown" : packetListener.protocol().id();
            PacketTap.dispatch(PacketDirection.INBOUND, phase, packet);
        }
    }

    @Inject(method = "setupOutboundProtocol", at = @At("HEAD"))
    private void pikselblok$trackOutboundPhase(ProtocolInfo<?> protocolInfo, CallbackInfo callbackInfo) {
        pikselblok$outboundPhase = protocolInfo.id().id();
    }

    // Every other send overload ends up here.
    @Inject(
            method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V",
            at = @At("HEAD"))
    private void pikselblok$tapOutbound(
            Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush, CallbackInfo callbackInfo) {
        if (isClientSide()) {
            PacketTap.dispatch(PacketDirection.OUTBOUND, pikselblok$outboundPhase, packet);
        }
    }

    // In singleplayer the integrated server's own connections are Connection objects too; skip them.
    private boolean isClientSide() {
        return ((Connection) (Object) this).getReceiving() == PacketFlow.CLIENTBOUND;
    }
}
