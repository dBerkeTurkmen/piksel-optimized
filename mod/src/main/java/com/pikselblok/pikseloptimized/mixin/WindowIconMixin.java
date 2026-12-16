package com.pikselblok.pikseloptimized.mixin;

import com.mojang.blaze3d.platform.Window;
import com.pikselblok.pikseloptimized.PikselOptimizedBranding;
import java.io.InputStream;
import java.util.List;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Window.class)
abstract class WindowIconMixin {
    // The public setIcon reads the vanilla icons from the vanilla pack; a resource pack cannot replace them.
    @ModifyArg(
            method = "setIcon(Lnet/minecraft/server/packs/PackMetadataResources;Lcom/mojang/blaze3d/platform/IconSet;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;setIcon(Ljava/util/List;)V"))
    private List<IoSupplier<InputStream>> pikselOptimized$useOwnIcons(List<IoSupplier<InputStream>> vanillaIcons) {
        return PikselOptimizedBranding.windowIcons();
    }
}
