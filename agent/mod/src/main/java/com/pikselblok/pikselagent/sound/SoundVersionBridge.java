package com.pikselblok.pikselagent.sound;

import net.minecraft.client.sounds.SoundManager;

/** 26.4: SoundEventListener gained a soundEngineLoaded flag. Older copies: versions/26.3 and agent/mod-1.21.11. */
final class SoundVersionBridge {
    private SoundVersionBridge() {}

    static void addListener(SoundManager soundManager, SoundPlayObserver observer) {
        soundManager.addListener((sound, soundEvent, range, soundEngineLoaded) ->
                observer.onSoundPlayed(sound, soundEvent, range));
    }
}
