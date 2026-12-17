package com.pikselblok.pikselagent.recording;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.pikselblok.pikselagent.AgentClientMod;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.jspecify.annotations.Nullable;

/**
 * One recording. A scheduler thread asks the render thread for a frame at the requested rate (at most one capture in
 * flight); the frame read-back hands the image to a bounded {@link FrameDropQueue}; a writer thread scales and writes
 * PNGs, then runs ffmpeg. The render thread only copies the frame, which vanilla screenshots do too.
 */
final class RecordingSession {
    enum State { RECORDING, WRITING, ENCODING, DONE, FAILED }

    private static final int QUEUE_CAPACITY = 6;
    private static final long POLL_MILLIS = 100;
    private static final long IN_FLIGHT_GRACE_NANOS = TimeUnit.SECONDS.toNanos(2);

    private final Minecraft minecraft;
    private final RecordingSettings settings;
    private final Path directory;
    private final FrameDropQueue<NativeImage> queue = new FrameDropQueue<>(QUEUE_CAPACITY);
    private final ScheduledExecutorService captureScheduler;
    private final AtomicBoolean captureInFlight = new AtomicBoolean(false);
    private final AtomicBoolean stopRequested = new AtomicBoolean(false);
    private final AtomicLong skippedWhileCapturing = new AtomicLong();
    private final CompletableFuture<Void> finished = new CompletableFuture<>();
    private final long startNanos = System.nanoTime();
    private volatile long stopNanos = 0;
    private volatile State state = State.RECORDING;
    private volatile String stopReason = "";
    private volatile int writtenFrames = 0;
    private volatile int failedFrames = 0;
    private volatile int outputWidth = 0;
    private volatile int outputHeight = 0;
    private volatile @Nullable String error;
    private volatile @Nullable Path mp4Path;
    private volatile @Nullable Path gifPath;
    private volatile @Nullable String encodeNote;

    RecordingSession(Minecraft minecraft, RecordingSettings settings, Path directory) {
        this.minecraft = minecraft;
        this.settings = settings;
        this.directory = directory;
        this.captureScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "piksel-agent-record-capture");
            thread.setDaemon(true);
            return thread;
        });
    }

    void start() {
        long periodMicros = Math.round(1_000_000.0 / settings.framesPerSecond());
        captureScheduler.scheduleAtFixedRate(this::captureTick, 0, periodMicros, TimeUnit.MICROSECONDS);
        Thread writer = new Thread(this::writeAndEncode, "piksel-agent-record-writer");
        writer.setDaemon(true);
        writer.start();
    }

    /** Idempotent; returns at once. The writer finishes the queued frames and encodes afterwards. */
    void requestStop(String reason) {
        if (stopRequested.compareAndSet(false, true)) {
            stopNanos = System.nanoTime();
            stopReason = reason;
            state = State.WRITING;
            captureScheduler.shutdown();
        }
    }

    CompletableFuture<Void> finished() {
        return finished;
    }

    boolean isFinished() {
        return finished.isDone();
    }

    private void captureTick() {
        if (stopRequested.get()) {
            return;
        }
        if (System.nanoTime() - startNanos >= TimeUnit.SECONDS.toNanos(settings.maxSeconds())) {
            requestStop("maxSeconds reached");
            return;
        }
        if (!captureInFlight.compareAndSet(false, true)) {
            skippedWhileCapturing.incrementAndGet();
            return;
        }
        minecraft.execute(() -> {
            try {
                Screenshot.takeScreenshot(GameVersionBridge.mainRenderTarget(minecraft), image -> {
                    captureInFlight.set(false);
                    if (!queue.offer(image)) {
                        image.close();
                    }
                });
            } catch (RuntimeException exception) {
                captureInFlight.set(false);
                error = "frame capture failed: " + exception.getMessage();
            }
        });
    }

    private void writeAndEncode() {
        try {
            while (!queue.isClosedAndEmpty()) {
                if (stopRequested.get()
                        && (!captureInFlight.get() || System.nanoTime() - stopNanos > IN_FLIGHT_GRACE_NANOS)) {
                    queue.close();
                }
                NativeImage image = queue.poll(POLL_MILLIS);
                if (image != null) {
                    writeFrame(image);
                }
            }
            encode();
            state = State.DONE;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            error = "recording writer interrupted";
            state = State.FAILED;
        } catch (RuntimeException exception) {
            AgentClientMod.LOGGER.warn("recording failed", exception);
            error = String.valueOf(exception.getMessage());
            state = State.FAILED;
        } finally {
            finished.complete(null);
        }
    }

    private void writeFrame(NativeImage image) {
        try (NativeImage source = image) {
            if (outputWidth == 0) {
                RecordingSettings.FrameRectangle firstRegion = region(source);
                outputWidth = RecordingSettings.scaledSize(firstRegion.width(), settings.scale());
                outputHeight = RecordingSettings.scaledSize(firstRegion.height(), settings.scale());
            }
            RecordingSettings.FrameRectangle region = region(source);
            Path file = directory.resolve(String.format(Locale.ROOT, FfmpegEncoder.FRAME_PATTERN, writtenFrames + 1));
            // Every frame gets the first frame's size, so a window resize cannot break the ffmpeg image sequence.
            try (NativeImage scaled = new NativeImage(outputWidth, outputHeight, false)) {
                source.resizeSubRectTo(region.x(), region.y(), region.width(), region.height(), scaled);
                scaled.writeToFile(file);
            }
            writtenFrames++;
        } catch (IOException | RuntimeException exception) {
            failedFrames++;
            error = "could not write a frame: " + exception.getMessage();
        }
    }

    private RecordingSettings.FrameRectangle region(NativeImage source) {
        RecordingSettings.FrameRectangle crop = settings.crop();
        RecordingSettings.FrameRectangle full =
                new RecordingSettings.FrameRectangle(0, 0, source.getWidth(), source.getHeight());
        return crop == null ? full : crop.clampTo(source.getWidth(), source.getHeight());
    }

    private void encode() {
        if (writtenFrames == 0 || !(settings.encodeMp4() || settings.encodeGif())) {
            return;
        }
        Optional<Path> ffmpeg = FfmpegEncoder.findOnPath();
        if (ffmpeg.isEmpty()) {
            encodeNote = "ffmpeg is not on PATH; only the PNG frames were written";
            return;
        }
        state = State.ENCODING;
        double capturedSeconds = Math.max(0.001, (stopNanos - startNanos) / 1e9);
        double measuredRate = Math.min(settings.framesPerSecond(), writtenFrames / capturedSeconds);
        try {
            if (settings.encodeMp4()) {
                mp4Path = FfmpegEncoder.encodeMp4(ffmpeg.get(), directory, measuredRate);
            }
            if (settings.encodeGif()) {
                gifPath = FfmpegEncoder.encodeGif(ffmpeg.get(), directory, measuredRate);
            }
        } catch (IOException exception) {
            error = "encoding failed: " + exception.getMessage();
        }
    }

    JsonObject statusJson() {
        JsonObject json = new JsonObject();
        json.addProperty("state", state.name().toLowerCase(Locale.ROOT));
        json.addProperty("directory", directory.toAbsolutePath().toString());
        long endNanos = stopRequested.get() ? stopNanos : System.nanoTime();
        json.addProperty("elapsedMillis", TimeUnit.NANOSECONDS.toMillis(endNanos - startNanos));
        json.addProperty("fps", settings.framesPerSecond());
        json.addProperty("maxSeconds", settings.maxSeconds());
        json.addProperty("scale", settings.scale());
        json.addProperty("writtenFrames", writtenFrames);
        json.addProperty("droppedFrames", queue.droppedCount());
        json.addProperty("skippedWhileCapturing", skippedWhileCapturing.get());
        json.addProperty("queuedFrames", queue.size());
        json.addProperty("failedFrames", failedFrames);
        json.addProperty("width", outputWidth);
        json.addProperty("height", outputHeight);
        if (!stopReason.isEmpty()) {
            json.addProperty("stopReason", stopReason);
        }
        addOptionalPath(json, "mp4Path", mp4Path);
        addOptionalPath(json, "gifPath", gifPath);
        if (encodeNote != null) {
            json.addProperty("note", encodeNote);
        }
        if (error != null) {
            json.addProperty("error", error);
        }
        return json;
    }

    private static void addOptionalPath(JsonObject json, String name, @Nullable Path path) {
        if (path != null) {
            json.addProperty(name, path.toAbsolutePath().toString());
        }
    }
}
