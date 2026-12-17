package com.pikselblok.pikselagent.recording;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import org.jspecify.annotations.Nullable;

/** Validated /record/start options. */
record RecordingSettings(
        int framesPerSecond,
        int maxSeconds,
        double scale,
        RecordingSettings.@Nullable FrameRectangle crop,
        boolean encodeMp4,
        boolean encodeGif) {
    static final int DEFAULT_FPS = 10;
    static final int MAX_FPS = 30;
    static final int DEFAULT_MAX_SECONDS = 30;
    static final int MAX_SECONDS = 300;
    static final double DEFAULT_SCALE = 2.0;
    static final double MAX_SCALE = 16.0;

    /** In pixels of the full-resolution frame. */
    record FrameRectangle(int x, int y, int width, int height) {
        /** The part of this rectangle inside a frame of the given size, at least 1x1. */
        FrameRectangle clampTo(int frameWidth, int frameHeight) {
            int left = Math.clamp(x, 0, frameWidth - 1);
            int top = Math.clamp(y, 0, frameHeight - 1);
            int clampedWidth = Math.clamp(width, 1, frameWidth - left);
            int clampedHeight = Math.clamp(height, 1, frameHeight - top);
            return new FrameRectangle(left, top, clampedWidth, clampedHeight);
        }
    }

    static RecordingSettings fromRequest(ApiRequest request) {
        int framesPerSecond = request.optionalInt("fps", DEFAULT_FPS);
        if (framesPerSecond < 1 || framesPerSecond > MAX_FPS) {
            throw new IllegalArgumentException("fps must be 1-" + MAX_FPS);
        }
        int maxSeconds = request.optionalInt("maxSeconds", DEFAULT_MAX_SECONDS);
        if (maxSeconds < 1 || maxSeconds > MAX_SECONDS) {
            throw new IllegalArgumentException("maxSeconds must be 1-" + MAX_SECONDS);
        }
        double scale = request.optionalDouble("scale", DEFAULT_SCALE);
        if (!(scale >= 1.0 && scale <= MAX_SCALE)) {
            throw new IllegalArgumentException("scale must be 1-" + MAX_SCALE + " (2 = half width and height)");
        }
        FrameRectangle crop = null;
        if (request.has("crop")) {
            JsonObject cropJson = request.requiredJson("crop").getAsJsonObject();
            crop = new FrameRectangle(
                    requiredCropField(cropJson, "x"),
                    requiredCropField(cropJson, "y"),
                    requiredCropField(cropJson, "width"),
                    requiredCropField(cropJson, "height"));
            if (crop.width() < 1 || crop.height() < 1 || crop.x() < 0 || crop.y() < 0) {
                throw new IllegalArgumentException("crop needs x, y >= 0 and width, height >= 1");
            }
        }
        return new RecordingSettings(
                framesPerSecond,
                maxSeconds,
                scale,
                crop,
                request.optionalBoolean("mp4", true),
                request.optionalBoolean("gif", false));
    }

    /** Output size for a source region, never below 1 pixel. */
    static int scaledSize(int sourcePixels, double scale) {
        return Math.max(1, (int) Math.round(sourcePixels / scale));
    }

    private static int requiredCropField(JsonObject cropJson, String name) {
        if (!cropJson.has(name) || cropJson.get(name).isJsonNull()) {
            throw new IllegalArgumentException("crop." + name + " is missing");
        }
        return cropJson.get(name).getAsInt();
    }
}
