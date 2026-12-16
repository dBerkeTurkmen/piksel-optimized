package com.pikselblok.pikseloptimized.mixin;

import com.pikselblok.pikseloptimized.PikselOptimizedBranding;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftTitleMixin {
    @Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
    private void pikselOptimized$renameTitle(CallbackInfoReturnable<String> callback) {
        callback.setReturnValue(PikselOptimizedBranding.windowTitle(callback.getReturnValue()));
    }
}
