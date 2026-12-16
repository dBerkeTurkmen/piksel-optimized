package com.pikselblok.pikseloptimized.mixin;

import com.mojang.blaze3d.platform.IconSet;
import com.mojang.blaze3d.platform.Window;
import com.pikselblok.pikseloptimized.PikselOptimizedBranding;
import java.io.InputStream;
import java.util.List;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 26.1.2 and 26.2 copy (as on 1.21.11): the GLFW setIcon builds the icons inline from IconSet.getStandardIcons. */
@Mixin(Window.class)
abstract class WindowIconMixin {
    @Redirect(
            method = "setIcon",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/platform/IconSet;getStandardIcons(Lnet/minecraft/server/packs/PackResources;)Ljava/util/List;"))
    private List<IoSupplier<InputStream>> pikselOptimized$useOwnIcons(IconSet iconSet, PackResources vanillaPack) {
        return PikselOptimizedBranding.windowIcons();
    }
}
