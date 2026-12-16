package com.pikselblok.pikselagent.camera.mixin;

import com.mojang.blaze3d.platform.Window;
import com.pikselblok.pikselagent.camera.CameraMode;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 26.1.2 and 26.2 copy: the window is still a GLFW window (26.3: SDL). 26.2 shows it again later from Minecraft
// (glfwShowWindow), so there only the focus override works; build lab cameras run 26.3 and newer.
@Mixin(Window.class)
abstract class CameraWindowMixin {
    @Inject(
            method = "createGlfwWindow",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J"))
    private static void pikselblok$hideCameraWindow(CallbackInfoReturnable<Long> callback) {
        if (CameraMode.ENABLED) {
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        }
    }

    // Window starts out "focused" and a hidden window never gets a focus event, so the game would grab the mouse
    // as soon as it enters a world. Unfocused, MouseHandler.grabMouse returns early.
    @Inject(method = "isFocused", at = @At("HEAD"), cancellable = true)
    private void pikselblok$cameraNeverFocused(CallbackInfoReturnable<Boolean> callback) {
        if (CameraMode.ENABLED) {
            callback.setReturnValue(false);
        }
    }
}
