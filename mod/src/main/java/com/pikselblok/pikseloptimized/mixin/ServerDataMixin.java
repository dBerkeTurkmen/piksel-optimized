package com.pikselblok.pikseloptimized.mixin;

import com.pikselblok.pikseloptimized.ServerBrowser;
import com.pikselblok.pikseloptimized.ServerIconCache;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Saves each icon to its own file instead of servers.dat; see ServerIconCache. Old files with icons still load. */
@Mixin(ServerData.class)
abstract class ServerDataMixin {
    @Inject(method = "write", at = @At("RETURN"))
    private void serverBrowser$moveIconToCache(CallbackInfoReturnable<CompoundTag> callback) {
        ServerData server = (ServerData) (Object) this;
        byte[] icon = server.getIconBytes();
        if (icon != null) {
            ServerIconCache.store(ServerBrowser.key(server), icon);
        }
        callback.getReturnValue().remove("icon");
    }
}
