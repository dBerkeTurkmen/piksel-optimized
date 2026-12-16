package com.pikselblok.pikseloptimized;

import java.util.HashMap;
import java.util.Map;

/** Last ping result of one server, stored on disk so a row shows it the moment the screen opens. */
public record ServerStatusSnapshot(
        long pingedAtMillis,
        boolean reachable,
        String motdJson,
        boolean hasPlayers,
        int online,
        int max,
        String version,
        int protocol,
        long pingMillis) {

    /** Per address the later ping wins: both Prism instances write the same file. */
    public static Map<String, ServerStatusSnapshot> newestPerKey(
            Map<String, ServerStatusSnapshot> first, Map<String, ServerStatusSnapshot> second) {
        Map<String, ServerStatusSnapshot> merged = new HashMap<>(first);
        second.forEach((key, snapshot) -> merged.merge(
                key, snapshot, (old, candidate) -> candidate.pingedAtMillis() > old.pingedAtMillis() ? candidate : old));
        return merged;
    }

    /** Drops servers nobody pinged since the cutoff, so removed servers do not stay in the file forever. */
    public static Map<String, ServerStatusSnapshot> pingedSince(
            Map<String, ServerStatusSnapshot> snapshots, long cutoffMillis) {
        Map<String, ServerStatusSnapshot> kept = new HashMap<>();
        snapshots.forEach((key, snapshot) -> {
            if (snapshot.pingedAtMillis() >= cutoffMillis) {
                kept.put(key, snapshot);
            }
        });
        return kept;
    }
}
