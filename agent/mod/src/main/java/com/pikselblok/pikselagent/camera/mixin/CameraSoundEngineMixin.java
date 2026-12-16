package com.pikselblok.pikselagent.camera.mixin;

import com.pikselblok.pikselagent.camera.CameraMode;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Volume 0 still opens the audio device; with the library never loaded, SoundEngine skips every sound.
@Mixin(SoundEngine.class)
abstract class CameraSoundEngineMixin {
    @Inject(method = "loadLibrary", at = @At("HEAD"), cancellable = true)
    private void pikselblok$noAudioForCameras(CallbackInfo callback) {
        if (CameraMode.ENABLED) {
            callback.cancel();
        }
    }
}
