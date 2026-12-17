package com.pikselblok.pikselagent.recording;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/** Turns a folder of frame-%05d.png files into an mp4 or gif with the ffmpeg found on PATH. */
final class FfmpegEncoder {
    static final String FRAME_PATTERN = "frame-%05d.png";
    private static final long ENCODE_TIMEOUT_MINUTES = 10;

    private FfmpegEncoder() {}

    static Optional<Path> findOnPath() {
        String path = System.getenv("PATH");
        if (path == null) {
            return Optional.empty();
        }
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        String executableName = windows ? "ffmpeg.exe" : "ffmpeg";
        for (String directory : path.split(File.pathSeparator)) {
            if (directory.isBlank()) {
                continue;
            }
            Path candidate;
            try {
                candidate = Path.of(directory.strip().replace("\"", "")).resolve(executableName);
            } catch (RuntimeException invalidPathEntry) {
                continue;
            }
            if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /** x264 needs even dimensions, hence the pad filter. Input rate is the measured rate, so playback is real time. */
    static Path encodeMp4(Path ffmpeg, Path directory, double inputFramesPerSecond) throws IOException {
        Path output = directory.resolve("recording.mp4");
        run(directory, List.of(
                ffmpeg.toString(), "-y", "-hide_banner", "-loglevel", "error",
                "-framerate", formatRate(inputFramesPerSecond),
                "-i", FRAME_PATTERN,
                "-vf", "pad=ceil(iw/2)*2:ceil(ih/2)*2",
                "-c:v", "libx264", "-pix_fmt", "yuv420p", "-preset", "veryfast",
                output.getFileName().toString()),
                "ffmpeg-mp4.log");
        return output;
    }

    static Path encodeGif(Path ffmpeg, Path directory, double inputFramesPerSecond) throws IOException {
        Path output = directory.resolve("recording.gif");
        run(directory, List.of(
                ffmpeg.toString(), "-y", "-hide_banner", "-loglevel", "error",
                "-framerate", formatRate(inputFramesPerSecond),
                "-i", FRAME_PATTERN,
                "-vf", "split[frames][copy];[copy]palettegen[palette];[frames][palette]paletteuse",
                output.getFileName().toString()),
                "ffmpeg-gif.log");
        return output;
    }

    private static void run(Path directory, List<String> command, String logName) throws IOException {
        Path log = directory.resolve(logName);
        Process process = new ProcessBuilder(command)
                .directory(directory.toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        try {
            if (!process.waitFor(ENCODE_TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                process.destroyForcibly();
                throw new IOException("ffmpeg did not finish in " + ENCODE_TIMEOUT_MINUTES + " minutes, see " + log);
            }
        } catch (InterruptedException exception) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("interrupted while ffmpeg was running", exception);
        }
        if (process.exitValue() != 0) {
            throw new IOException("ffmpeg exited with " + process.exitValue() + ", see " + log);
        }
    }

    private static String formatRate(double framesPerSecond) {
        return String.format(Locale.ROOT, "%.3f", Math.max(0.1, framesPerSecond));
    }
}
