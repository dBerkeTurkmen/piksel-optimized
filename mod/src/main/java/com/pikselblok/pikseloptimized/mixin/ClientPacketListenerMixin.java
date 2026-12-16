package com.pikselblok.pikseloptimized.mixin;

import com.pikselblok.pikseloptimized.ProtocolFallback;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
    @Inject(method = "handleLogin", at = @At("TAIL"))
    private void serverBrowser$markReachedPlay(ClientboundLoginPacket packet, CallbackInfo callback) {
        ProtocolFallback.onPlayLogin();
    }
}
