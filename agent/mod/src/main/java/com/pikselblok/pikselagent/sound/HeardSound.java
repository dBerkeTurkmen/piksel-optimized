package com.pikselblok.pikselagent.sound;

import org.jspecify.annotations.Nullable;

/**
 * One sound the client started playing, as the player heard it.
 *
 * @param category SoundSource name: master, music, record, weather, block, hostile, neutral, player, ambient, voice, ui
 * @param relativeToListener true for sounds positioned on the listener (UI clicks, music); distance is then 0 and
 *     direction "self"
 * @param range attenuation distance in blocks: beyond it the sound is silent
 * @param subtitle subtitle text in the client's language, null when the sound has none
 */
record HeardSound(
        long sequence,
        long epochMillis,
        String id,
        String category,
        double x,
        double y,
        double z,
        boolean relativeToListener,
        double distance,
        double relativeYawDegrees,
        String direction,
        double heightDifference,
        float volume,
        float pitch,
        float range,
        boolean looping,
        @Nullable String subtitle) {}
