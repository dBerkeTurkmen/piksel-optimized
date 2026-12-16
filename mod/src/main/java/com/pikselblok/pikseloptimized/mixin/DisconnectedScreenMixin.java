package com.pikselblok.pikseloptimized.mixin;

import com.pikselblok.pikseloptimized.ProtocolFallback;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisconnectedScreen.class)
abstract class DisconnectedScreenMixin {
    // Every other constructor delegates to this one.
    @Inject(
            method = "<init>(Lnet/minecraft/client/gui/screens/Screen;Lnet/minecraft/network/chat/Component;"
                    + "Lnet/minecraft/network/DisconnectionDetails;Lnet/minecraft/network/chat/Component;)V",
            at = @At("RETURN"))
    private void serverBrowser$pinBrokenServerToFallbackProtocol(
            Screen parent, Component title, DisconnectionDetails details, Component buttonText, CallbackInfo callback) {
        ProtocolFallback.onDisconnected(details.reason());
    }
}
