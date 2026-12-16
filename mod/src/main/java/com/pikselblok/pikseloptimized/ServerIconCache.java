package com.pikselblok.pikseloptimized;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server icons live as one PNG per server next to the shared servers.dat instead of inside it. With ~400 servers the
 * icons made servers.dat 3.6 MB, rewritten on the render thread after every ping round and parsed on every screen
 * opening; without them it is a few dozen KB. Icons are read only for rows that are drawn.
 * Thread-safe: vanilla also saves the list from its own IO thread (ServerList.saveSingleServer).
 */
public final class ServerIconCache {
    private static final Logger LOGGER = LoggerFactory.getLogger("piksel-optimized");
    private static final Path DIRECTORY = SharedServerList.DIRECTORY.resolve("icons");
    private static final byte[] NO_ICON = new byte[0];
    private static final Map<String, byte[]> KNOWN = new ConcurrentHashMap<>();
    private static final ExecutorService FILE_WRITER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "piksel-optimized-icons");
        thread.setDaemon(true);
        return thread;
    });

    private ServerIconCache() {}

    public static byte @Nullable [] load(String key) {
        byte[] icon = KNOWN.computeIfAbsent(key, ServerIconCache::readFile);
        return icon.length == 0 ? null : icon;
    }

    public static void store(String key, byte[] icon) {
        byte[] previous = KNOWN.put(key, icon);
        if (previous != null && Arrays.equals(previous, icon)) {
            return;
        }
        FILE_WRITER.execute(() -> writeFile(key, icon));
    }

    static String fileName(String key) {
        return key.replaceAll("[^a-z0-9.-]", "_") + ".png";
    }

    private static byte[] readFile(String key) {
        Path file = DIRECTORY.resolve(fileName(key));
        try {
            return Files.exists(file) ? Files.readAllBytes(file) : NO_ICON;
        } catch (IOException exception) {
            LOGGER.warn("Could not read the icon of {}", key, exception);
            return NO_ICON;
        }
    }

    private static void writeFile(String key, byte[] icon) {
        Path file = DIRECTORY.resolve(fileName(key));
        try {
            if (Files.exists(file) && Arrays.equals(Files.readAllBytes(file), icon)) {
                return;
            }
            Files.createDirectories(DIRECTORY);
            Path temp = Files.createTempFile(DIRECTORY, "icon", ".tmp");
            Files.write(temp, icon);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException exception) {
            LOGGER.warn("Could not save the icon of {}", key, exception);
        }
    }
}
