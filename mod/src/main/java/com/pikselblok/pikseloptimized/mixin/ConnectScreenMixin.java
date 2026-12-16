package com.pikselblok.pikseloptimized.mixin;

import com.pikselblok.pikseloptimized.ProtocolFallback;
import com.pikselblok.pikseloptimized.ServerBrowser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConnectScreen.class)
abstract class ConnectScreenMixin {
    @Inject(method = "startConnecting", at = @At("HEAD"))
    private static void serverBrowser$rememberJoiningServer(
            Screen parent,
            Minecraft minecraft,
            ServerAddress address,
            ServerData server,
            boolean quickPlay,
            @Nullable TransferState transferState,
            CallbackInfo callback) {
        ProtocolFallback.onConnectStarted(server);
        // LAN worlds change address every session; remembering them would only fill the Recent tab with dead entries.
        if (!server.isLan()) {
            ServerBrowser.CONFIG.rememberPlayed(ServerBrowser.key(server));
        }
    }
}
