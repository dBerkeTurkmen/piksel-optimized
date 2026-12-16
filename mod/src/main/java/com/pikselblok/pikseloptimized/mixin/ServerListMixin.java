package com.pikselblok.pikseloptimized.mixin;

import com.pikselblok.pikseloptimized.SharedServerList;
import java.io.File;
import java.nio.file.Path;
import net.minecraft.client.multiplayer.ServerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerList.class)
abstract class ServerListMixin {
    // load() and save() each resolve servers.dat (and save's temp and backup files) against gameDirectory.toPath().
    @Redirect(
            method = {"load", "save"},
            at = @At(value = "INVOKE", target = "Ljava/io/File;toPath()Ljava/nio/file/Path;"))
    private Path serverBrowser$useSharedDirectory(File gameDirectory) {
        return SharedServerList.directory(gameDirectory);
    }

    @Inject(method = {"load", "save"}, at = @At("TAIL"))
    private void serverBrowser$rememberModifiedTime(CallbackInfo callback) {
        SharedServerList.rememberModifiedTime();
    }
}
