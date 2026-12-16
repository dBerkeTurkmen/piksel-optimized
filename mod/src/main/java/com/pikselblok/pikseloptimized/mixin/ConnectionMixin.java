package com.pikselblok.pikseloptimized.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pikselblok.pikseloptimized.ServerPingScheduler;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelOption;
import java.net.InetAddress;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla sets no connect timeout, so a ping to a dead host blocks its thread until Windows gives up (~21 s,
 * measured). Only our ping threads get the short timeout; joining a server keeps the vanilla behavior.
 * WrapOperation, not Redirect: ViaFabricPlus wraps the same call, and two Redirects on one call crash.
 */
@Mixin(Connection.class)
abstract class ConnectionMixin {
    @WrapOperation(
            method = "connect",
            at = @At(
                    value = "INVOKE",
                    target = "Lio/netty/bootstrap/Bootstrap;connect(Ljava/net/InetAddress;I)Lio/netty/channel/ChannelFuture;"))
    private static ChannelFuture serverBrowser$shortConnectTimeoutForPings(
            Bootstrap bootstrap, InetAddress address, int port, Operation<ChannelFuture> original) {
        if (ServerPingScheduler.isPingThread()) {
            bootstrap.option(ChannelOption.CONNECT_TIMEOUT_MILLIS, ServerPingScheduler.CONNECT_TIMEOUT_MILLIS);
        }
        return original.call(bootstrap, address, port);
    }
}
