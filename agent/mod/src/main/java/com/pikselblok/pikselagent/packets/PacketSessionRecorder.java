package com.pikselblok.pikselagent.packets;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/** Owns the one active recording session (if any) and the folder of finished session files. */
final class PacketSessionRecorder {
    private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    private static final int MAX_NAME_CHARS = 40;

    record SessionFile(String fileName, Path path, long bytes, long modifiedEpochMillis) {}

    private final Supplier<Path> sessionDirectorySupplier;
    private final int queueCapacity;
    private volatile @Nullable PacketSessionWriter activeWriter;

    PacketSessionRecorder(Supplier<Path> sessionDirectorySupplier, int queueCapacity) {
        this.sessionDirectorySupplier = sessionDirectorySupplier;
        this.queueCapacity = queueCapacity;
    }

    /** Called on Netty and sending threads; never blocks. */
    void offer(PacketLogEntry entry) {
        PacketSessionWriter writer = activeWriter;
        if (writer != null) {
            writer.offer(entry);
        }
    }

    synchronized PacketSessionWriter.Status start(@Nullable String name, PacketFilter filter) {
        PacketSessionWriter running = activeWriter;
        if (running != null) {
            throw new IllegalStateException(
                    "a session is already recording to " + running.status().path() + "; stop it first");
        }
        Path directory = sessionDirectorySupplier.get();
        try {
            Files.createDirectories(directory);
        } catch (IOException exception) {
            throw new UncheckedIOException("could not create " + directory, exception);
        }
        Path file = directory.resolve(fileName(LocalDateTime.now(), name));
        PacketSessionWriter writer = PacketSessionWriter.start(file, filter, queueCapacity);
        activeWriter = writer;
        return writer.status();
    }

    synchronized PacketSessionWriter.Status stop() {
        PacketSessionWriter writer = activeWriter;
        if (writer == null) {
            throw new IllegalStateException("no session is recording; start one with /packets/session/start");
        }
        activeWriter = null;
        return writer.stopAndAwait();
    }

    PacketSessionWriter.@Nullable Status activeStatus() {
        PacketSessionWriter writer = activeWriter;
        return writer == null ? null : writer.status();
    }

    List<SessionFile> listFiles(int limit) {
        Path directory = sessionDirectorySupplier.get();
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        List<SessionFile> files = new ArrayList<>();
        try (Stream<Path> paths = Files.list(directory)) {
            for (Path path : paths.filter(path -> path.getFileName().toString().endsWith(".jsonl")).toList()) {
                files.add(new SessionFile(
                        path.getFileName().toString(),
                        path.toAbsolutePath(),
                        Files.size(path),
                        Files.getLastModifiedTime(path).toMillis()));
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("could not list " + directory, exception);
        }
        files.sort(Comparator.comparingLong(SessionFile::modifiedEpochMillis).reversed());
        return files.size() <= limit ? files : files.subList(0, limit);
    }

    static String fileName(LocalDateTime startedAt, @Nullable String name) {
        String timestamp = FILE_TIMESTAMP.format(startedAt);
        if (name == null) {
            return timestamp + ".jsonl";
        }
        String safeName = name.replaceAll("[^A-Za-z0-9_-]+", "_");
        safeName = safeName.substring(0, Math.min(safeName.length(), MAX_NAME_CHARS));
        return safeName.isEmpty() || safeName.equals("_") ? timestamp + ".jsonl" : timestamp + "-" + safeName + ".jsonl";
    }
}
