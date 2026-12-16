package com.pikselblok.pikselagent.camera.mixin;

import com.mojang.blaze3d.platform.Window;
import com.pikselblok.pikselagent.camera.CameraMode;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 1.21.11 creates its window with GLFW (26.3: SDL). Only the hidden window is ported: build lab cameras run 26.3,
// so the 26.3 "never focused" override (1.21.11 has no Window.isFocused) is left out.
@Mixin(Window.class)
abstract class CameraWindowMixin {
    @Inject(
            method = "<init>",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J",
                    remap = false))
    private void pikselblok$hideCameraWindow(CallbackInfo callback) {
        if (CameraMode.ENABLED) {
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        }
    }
}
