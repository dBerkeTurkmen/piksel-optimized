package com.pikselblok.pikselagent.sound;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;

/** Called on the client thread each time the sound engine starts a sound, the same hook vanilla subtitles use. */
@FunctionalInterface
interface SoundPlayObserver {
    void onSoundPlayed(SoundInstance sound, WeighedSoundEvents soundEvent, float range);
}
