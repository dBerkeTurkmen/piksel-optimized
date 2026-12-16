package com.pikselblok.pikseloptimized;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Online player counts per server in 15-minute buckets, for the details graph and the "rising" sort. Only filled
 * while a server list is open (that is when pings run), so gaps are normal. Main thread only, except the file write.
 */
public final class PlayerHistory {
    static final long BUCKET_MILLIS = Duration.ofMinutes(15).toMillis();
    private static final long KEEP_MILLIS = Duration.ofDays(3).toMillis();
    // The "rising" sort compares with the count about an hour ago; anything 45 minutes to 2 hours old will do.
    private static final long TREND_MIN_AGE_MILLIS = Duration.ofMinutes(45).toMillis();
    private static final long TREND_MAX_AGE_MILLIS = Duration.ofHours(2).toMillis();
    private static final Logger LOGGER = LoggerFactory.getLogger("piksel-optimized");
    private static final Path FILE = SharedServerList.DIRECTORY.resolve("player-history.json");
    private static final Gson GSON = new Gson();
    private static final Type FILE_TYPE = new TypeToken<Map<String, TreeMap<Long, Integer>>>() {}.getType();
    private static final ExecutorService FILE_WRITER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "piksel-optimized-player-history");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, TreeMap<Long, Integer>> HISTORY = new HashMap<>(readFile());
    private static boolean changed;

    private PlayerHistory() {}

    public static void record(String key, long millis, int online) {
        HISTORY.computeIfAbsent(key, ignored -> new TreeMap<>()).put(millis / BUCKET_MILLIS, online);
        changed = true;
    }

    /** Bucket index (time / BUCKET_MILLIS) to online players; empty when the server was never seen. */
    public static NavigableMap<Long, Integer> samples(String key) {
        TreeMap<Long, Integer> samples = HISTORY.get(key);
        return samples == null ? new TreeMap<>() : samples;
    }

    /** Players gained since about an hour ago, or null when there is no sample that old. */
    public static @Nullable Integer trend(String key, long nowMillis) {
        return trend(samples(key), nowMillis);
    }

    static @Nullable Integer trend(NavigableMap<Long, Integer> samples, long nowMillis) {
        Map.Entry<Long, Integer> latest = samples.lastEntry();
        Map.Entry<Long, Integer> earlier = samples.floorEntry((nowMillis - TREND_MIN_AGE_MILLIS) / BUCKET_MILLIS);
        if (latest == null || earlier == null || earlier.getKey() < (nowMillis - TREND_MAX_AGE_MILLIS) / BUCKET_MILLIS) {
            return null;
        }
        return latest.getValue() - earlier.getValue();
    }

    public static void saveIfChanged() {
        if (!changed) {
            return;
        }
        changed = false;
        Map<String, TreeMap<Long, Integer>> ours = new HashMap<>();
        HISTORY.forEach((key, samples) -> ours.put(key, new TreeMap<>(samples)));
        FILE_WRITER.execute(() -> writeFile(ours));
    }

    /** Both Prism instances write the file: buckets from both are kept, ours win where both have one. */
    static Map<String, TreeMap<Long, Integer>> merge(
            Map<String, TreeMap<Long, Integer>> theirs, Map<String, TreeMap<Long, Integer>> ours, long nowMillis) {
        long oldestBucket = (nowMillis - KEEP_MILLIS) / BUCKET_MILLIS;
        Map<String, TreeMap<Long, Integer>> merged = new HashMap<>();
        for (Map<String, TreeMap<Long, Integer>> source : List.of(theirs, ours)) {
            source.forEach((key, samples) -> {
                NavigableMap<Long, Integer> recent = samples.tailMap(oldestBucket, true);
                if (!recent.isEmpty()) {
                    merged.computeIfAbsent(key, ignored -> new TreeMap<>()).putAll(recent);
                }
            });
        }
        return merged;
    }

    private static void writeFile(Map<String, TreeMap<Long, Integer>> ours) {
        Map<String, TreeMap<Long, Integer>> merged = merge(readFile(), ours, System.currentTimeMillis());
        try {
            Files.createDirectories(FILE.getParent());
            Path temp = Files.createTempFile(FILE.getParent(), "player-history", ".tmp");
            Files.writeString(temp, GSON.toJson(merged, FILE_TYPE), StandardCharsets.UTF_8);
            Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException exception) {
            LOGGER.warn("Could not save the player history", exception);
        }
    }

    private static Map<String, TreeMap<Long, Integer>> readFile() {
        if (Files.notExists(FILE)) {
            return Map.of();
        }
        try {
            Map<String, TreeMap<Long, Integer>> history =
                    GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), FILE_TYPE);
            return history == null ? Map.of() : history;
        } catch (IOException | JsonParseException exception) {
            LOGGER.warn("Ignoring an unreadable player history", exception);
            return Map.of();
        }
    }
}
