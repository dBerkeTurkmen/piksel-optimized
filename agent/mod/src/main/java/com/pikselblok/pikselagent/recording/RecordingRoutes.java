package com.pikselblok.pikselagent.recording;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/** Video: frames of the game window to PNG files, then an mp4/gif when ffmpeg is on PATH. */
public final class RecordingRoutes {
    private static final long DEFAULT_STOP_WAIT_MILLIS = 30_000;
    // The MCP bridge aborts calls after 60 s by default.
    private static final long MAX_STOP_WAIT_MILLIS = 50_000;
    private static final DateTimeFormatter FOLDER_NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Object sessionLock = new Object();
    private @Nullable RecordingSession currentSession;

    private RecordingRoutes() {}

    public static void register(RouteTable table) {
        Minecraft minecraft = Minecraft.getInstance();
        RecordingRoutes routes = new RecordingRoutes();
        table.register("/record/start",
                "Start recording the game window (world, HUD and open screens, like /screenshot) as PNG frames into"
                        + " <game dir>/agent-client/recordings/<timestamp>/frame-00001.png... The game never waits"
                        + " for the encoder: when PNG writing falls behind, frames are dropped and counted"
                        + " (droppedFrames), so use a larger scale or lower fps if that number grows. Stops by itself"
                        + " after maxSeconds; then, if ffmpeg is on PATH, writes recording.mp4 (and recording.gif"
                        + " with gif=true) in the same folder at the measured frame rate, so playback is real time."
                        + " One recording at a time. Returns the /record/status fields.",
                JsonSchema.object()
                        .integer("fps", "Frames per second, 1-" + RecordingSettings.MAX_FPS + " (default " + RecordingSettings.DEFAULT_FPS + ")", false)
                        .integer("maxSeconds", "Stop after this many seconds, 1-" + RecordingSettings.MAX_SECONDS + " (default " + RecordingSettings.DEFAULT_MAX_SECONDS + ")", false)
                        .number("scale", "Downscale factor, 1-" + RecordingSettings.MAX_SCALE + ": 1 = full resolution, 2 = half width and height (default " + RecordingSettings.DEFAULT_SCALE + ")", false)
                        .anyObject("crop", "Optional rectangle {x, y, width, height} in full-resolution frame pixels, applied before scaling (clamped to the frame)", false)
                        .bool("mp4", "Encode recording.mp4 with ffmpeg when stopped (default true)", false)
                        .bool("gif", "Also encode recording.gif with ffmpeg when stopped (default false)", false)
                        .build(),
                false,
                request -> routes.start(minecraft, RecordingSettings.fromRequest(request)));
        table.register("/record/stop",
                "Stop the recording, write the queued frames and, if ffmpeg is on PATH, encode. Waits up to waitMs for"
                        + " that to finish; if state is still writing or encoding when it returns, poll /record/status"
                        + " until state is done. Returns the /record/status fields, including mp4Path/gifPath once"
                        + " encoded.",
                JsonSchema.object()
                        .integer("waitMs", "Longest wait for writing and encoding, 0-" + MAX_STOP_WAIT_MILLIS + " ms (default " + DEFAULT_STOP_WAIT_MILLIS + ")", false)
                        .build(),
                false,
                request -> {
                    long waitMillis = request.optionalLong("waitMs", DEFAULT_STOP_WAIT_MILLIS);
                    if (waitMillis < 0 || waitMillis > MAX_STOP_WAIT_MILLIS) {
                        throw new IllegalArgumentException("waitMs must be 0-" + MAX_STOP_WAIT_MILLIS);
                    }
                    return routes.stop(waitMillis);
                });
        table.register("/record/status",
                "State of the current or last recording: {state (idle, recording, writing, encoding, done, failed),"
                        + " directory, elapsedMillis, fps, maxSeconds, scale, writtenFrames, droppedFrames (encoder"
                        + " behind), skippedWhileCapturing (render thread behind), queuedFrames, failedFrames, width,"
                        + " height, stopReason, mp4Path, gifPath, note, error}.",
                JsonSchema.empty(), true,
                request -> routes.status());
    }

    private JsonObject start(Minecraft minecraft, RecordingSettings settings) {
        synchronized (sessionLock) {
            RecordingSession running = currentSession;
            if (running != null && !running.isFinished()) {
                throw new IllegalStateException("a recording is already running or encoding; /record/stop it first");
            }
            RecordingSession session = new RecordingSession(minecraft, settings, createFolder(minecraft));
            currentSession = session;
            session.start();
            return session.statusJson();
        }
    }

    private JsonObject stop(long waitMillis) {
        RecordingSession session;
        synchronized (sessionLock) {
            session = currentSession;
        }
        if (session == null) {
            throw new IllegalStateException("nothing was recorded yet; use /record/start");
        }
        session.requestStop("stopped by /record/stop");
        try {
            session.finished().get(waitMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException stillEncoding) {
            // The status says writing or encoding; the caller polls /record/status.
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while waiting for the recording to finish", exception);
        } catch (ExecutionException exception) {
            throw new IllegalStateException("recording failed: " + exception.getCause(), exception);
        }
        return session.statusJson();
    }

    private JsonObject status() {
        RecordingSession session;
        synchronized (sessionLock) {
            session = currentSession;
        }
        if (session == null) {
            JsonObject idle = new JsonObject();
            idle.addProperty("state", "idle");
            return idle;
        }
        return session.statusJson();
    }

    private static Path createFolder(Minecraft minecraft) {
        Path root = minecraft.gameDirectory.toPath().resolve("agent-client").resolve("recordings");
        String baseName = LocalDateTime.now().format(FOLDER_NAME);
        try {
            Files.createDirectories(root);
            Path folder = root.resolve(baseName);
            for (int suffix = 2; Files.exists(folder); suffix++) {
                folder = root.resolve(baseName + "-" + suffix);
            }
            return Files.createDirectory(folder);
        } catch (IOException exception) {
            throw new UncheckedIOException("could not create the recording folder under " + root, exception);
        }
    }
}
