package com.pikselblok.pikselagent.sound;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.LongFunction;

/** Ring buffer of heard sounds; written on the client thread, read on HTTP threads. */
final class SoundLog {
    record ReadResult(List<HeardSound> sounds, long nextSequence, long latestSequence, long oldestSequence) {}

    private final int capacity;
    private final ArrayDeque<HeardSound> sounds = new ArrayDeque<>();
    private long lastSequence = 0;

    SoundLog(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
        this.capacity = capacity;
    }

    /** Builds the entry with the next sequence number, so sequences match insertion order. */
    synchronized HeardSound add(LongFunction<HeardSound> entryWithSequence) {
        lastSequence++;
        HeardSound sound = entryWithSequence.apply(lastSequence);
        if (sounds.size() == capacity) {
            sounds.removeFirst();
        }
        sounds.addLast(sound);
        return sound;
    }

    synchronized long latestSequence() {
        return lastSequence;
    }

    /** Oldest matches first. An empty category set matches all; radius below 0 means no distance limit. */
    synchronized ReadResult read(long afterSequence, double radius, Set<String> categories, int limit) {
        List<HeardSound> matches = new ArrayList<>();
        boolean cutOffByLimit = false;
        for (HeardSound sound : sounds) {
            if (sound.sequence() <= afterSequence
                    || (radius >= 0 && sound.distance() > radius)
                    || !(categories.isEmpty() || categories.contains(sound.category()))) {
                continue;
            }
            if (matches.size() == limit) {
                cutOffByLimit = true;
                break;
            }
            matches.add(sound);
        }
        long nextSequence = cutOffByLimit ? matches.getLast().sequence() : Math.max(afterSequence, lastSequence);
        long oldestSequence = sounds.isEmpty() ? 0 : sounds.getFirst().sequence();
        return new ReadResult(matches, nextSequence, lastSequence, oldestSequence);
    }
}
