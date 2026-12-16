package com.pikselblok.pikselagent.camera.mixin;

import com.mojang.blaze3d.platform.Window;
import com.pikselblok.pikselagent.camera.CameraMode;
import org.lwjgl.sdl.SDLVideo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Window.class)
abstract class CameraWindowMixin {
    @ModifyArg(
            method = "createWindow",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"),
            index = 3)
    private long pikselblok$hideCameraWindow(long flags) {
        // High pixel density made the framebuffer follow the Windows display scale (1738x965 instead of 1280x720).
        return CameraMode.ENABLED
                ? (flags | SDLVideo.SDL_WINDOW_HIDDEN) & ~SDLVideo.SDL_WINDOW_HIGH_PIXEL_DENSITY
                : flags;
    }

    // Window starts out "focused" and a hidden window never gets a focus event, so the game would grab the mouse
    // (relative mouse mode) as soon as it enters a world. Unfocused, MouseHandler.grabMouse returns early.
    @Inject(method = "isFocused", at = @At("HEAD"), cancellable = true)
    private void pikselblok$cameraNeverFocused(CallbackInfoReturnable<Boolean> callback) {
        if (CameraMode.ENABLED) {
            callback.setReturnValue(false);
        }
    }
}
