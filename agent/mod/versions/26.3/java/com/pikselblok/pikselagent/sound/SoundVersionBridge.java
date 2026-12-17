package com.pikselblok.pikselagent.sound;

import net.minecraft.client.sounds.SoundManager;

/** 1.21.11 to 26.3: SoundEventListener takes (sound, soundEvent, range). Keep in step with the 26.4 copy. */
final class SoundVersionBridge {
    private SoundVersionBridge() {}

    static void addListener(SoundManager soundManager, SoundPlayObserver observer) {
        soundManager.addListener(observer::onSoundPlayed);
    }
}
