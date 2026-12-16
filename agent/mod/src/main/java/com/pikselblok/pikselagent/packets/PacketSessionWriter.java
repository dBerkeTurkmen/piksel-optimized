package com.pikselblok.pikselagent.packets;

import com.pikselblok.pikselagent.AgentClientMod;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.jspecify.annotations.Nullable;

/**
 * One recording session: packet threads put JSON lines into a bounded queue and a daemon thread writes them, so disk
 * I/O never runs on a Netty thread. A full queue drops the line and counts it rather than blocking.
 */
final class PacketSessionWriter {
    private static final long STOP_TIMEOUT_MILLIS = 10_000;
    private static final long POLL_MILLIS = 200;

    record Status(
            Path path, long startedEpochMillis, @Nullable Long stoppedEpochMillis, long linesWritten,
            long linesDropped, int linesQueued, @Nullable String writeError) {}

    private final Path file;
    private final PacketFilter filter;
    private final BlockingQueue<String> queue;
    private final long startedEpochMillis = System.currentTimeMillis();
    private final AtomicLong linesWritten = new AtomicLong();
    private final AtomicLong linesDropped = new AtomicLong();
    private final Thread writerThread;
    private volatile boolean stopping;
    private volatile @Nullable Long stoppedEpochMillis;
    private volatile @Nullable String writeError;

    private PacketSessionWriter(Path file, PacketFilter filter, int queueCapacity, BufferedWriter output) {
        this.file = file;
        this.filter = filter;
        this.queue = new ArrayBlockingQueue<>(queueCapacity);
        this.writerThread = new Thread(() -> drainUntilStopped(output), "piksel-agent-packet-session");
        writerThread.setDaemon(true);
    }

    /** Creates the file here, on the caller's thread, so a bad path fails the start call instead of the writer. */
    static PacketSessionWriter start(Path file, PacketFilter filter, int queueCapacity) {
        BufferedWriter output;
        try {
            output = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        } catch (IOException exception) {
            throw new UncheckedIOException("could not create session file " + file, exception);
        }
        PacketSessionWriter writer = new PacketSessionWriter(file.toAbsolutePath(), filter, queueCapacity, output);
        writer.writerThread.start();
        return writer;
    }

    void offer(PacketLogEntry entry) {
        if (stopping || writeError != null || !filter.matches(entry)) {
            return;
        }
        if (!queue.offer(PacketJson.sessionLine(entry))) {
            linesDropped.incrementAndGet();
        }
    }

    Status stopAndAwait() {
        stopping = true;
        try {
            writerThread.join(STOP_TIMEOUT_MILLIS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        stoppedEpochMillis = System.currentTimeMillis();
        return status();
    }

    Status status() {
        return new Status(
                file, startedEpochMillis, stoppedEpochMillis, linesWritten.get(), linesDropped.get(), queue.size(),
                writeError);
    }

    private void drainUntilStopped(BufferedWriter output) {
        try (output) {
            while (!stopping || !queue.isEmpty()) {
                String line = queue.poll(POLL_MILLIS, TimeUnit.MILLISECONDS);
                if (line == null) {
                    output.flush();
                    continue;
                }
                output.write(line);
                output.newLine();
                linesWritten.incrementAndGet();
                if (queue.isEmpty()) {
                    output.flush();
                }
            }
        } catch (IOException exception) {
            writeError = exception.toString();
            AgentClientMod.LOGGER.warn("packet session {} stopped writing", file, exception);
        } catch (InterruptedException exception) {
            writeError = "writer interrupted";
            Thread.currentThread().interrupt();
        }
    }
}
