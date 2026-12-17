package com.pikselblok.pikselagent.screen;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

public final class ScreenshotRoutes {
    private static final int DEFAULT_MAX_WIDTH = 1280;
    private static final int RETAINED_FILES = 50;
    private static final float DEFAULT_JPEG_QUALITY = 0.8f;

    private ScreenshotRoutes() {}

    public static void register(RouteTable table) {
        Minecraft minecraft = Minecraft.getInstance();
        table.register("/screenshot",
                "Capture the last finished game frame exactly as shown in the window: the world plus HUD, chat,"
                        + " open screens and menus (the GUI is drawn into the same frame; hide the HUD with /hud hidden=true"
                        + " for a world-only shot). Not an OS window capture. Writes an image file and returns"
                        + " {imagePath, width, height, sourceWidth, sourceHeight}. Optionally crop to a rectangle given"
                        + " in pixels of the full-resolution frame (crop is applied first), then downscale to"
                        + " maxWidth (aspect kept, never upscaled). The newest 50 screenshots are kept. With settle it"
                        + " first waits until the terrain around the player is drawn and adds {settled, settleMillis,"
                        + " blocker (only when not settled)}.",
                JsonSchema.object()
                        .integer("maxWidth", "Downscale to at most this many pixels wide (default 1280)", false)
                        .integer("cropX", "Left edge of the crop rectangle in full-frame pixels", false)
                        .integer("cropY", "Top edge of the crop rectangle in full-frame pixels", false)
                        .integer("cropWidth", "Crop width in full-frame pixels (clamped to the frame)", false)
                        .integer("cropHeight", "Crop height in full-frame pixels (clamped to the frame)", false)
                        .stringEnum("format", "png (default, lossless) or jpeg (smaller)", false, "png", "jpeg")
                        .number("quality", "JPEG quality 0.0-1.0 (default 0.8); ignored for png", false)
                        .bool("settle", "Wait for the terrain around the player to be drawn first (default false)", false)
                        .integer("timeoutMs", "With settle: longest wait in milliseconds (default 8000)", false)
                        .integer("minSettleMs", "With settle: shortest wait in milliseconds (default 150)", false)
                        .number("expectX", "With settle: x the player was just teleported to (give all three or none)", false)
                        .number("expectY", "With settle: y the player was just teleported to", false)
                        .number("expectZ", "With settle: z the player was just teleported to", false)
                        .build(),
                true,
                request -> {
                    boolean cropRequested = request.has("cropWidth") || request.has("cropHeight")
                            || request.has("cropX") || request.has("cropY");
                    ImageResample.Rectangle requestedCrop = cropRequested
                            ? new ImageResample.Rectangle(
                                    request.optionalInt("cropX", 0),
                                    request.optionalInt("cropY", 0),
                                    request.optionalInt("cropWidth", Integer.MAX_VALUE),
                                    request.optionalInt("cropHeight", Integer.MAX_VALUE))
                            : null;
                    String format = request.optionalString("format", "png").toLowerCase(Locale.ROOT);
                    if (!format.equals("png") && !format.equals("jpeg")) {
                        throw new IllegalArgumentException("format must be png or jpeg");
                    }
                    float quality = (float) request.optionalDouble("quality", DEFAULT_JPEG_QUALITY);
                    if (quality <= 0 || quality > 1) {
                        throw new IllegalArgumentException("quality must be above 0 and at most 1");
                    }
                    int maxWidth = request.optionalInt("maxWidth", DEFAULT_MAX_WIDTH);
                    ScreenshotSettle.Result settle = request.optionalBoolean("settle", false)
                            ? ScreenshotSettle.await(minecraft, ScreenshotSettle.Request.fromApiRequest(request))
                            : null;
                    JsonObject json = takeScreenshot(minecraft, requestedCrop, maxWidth, format, quality);
                    if (settle != null) {
                        json.addProperty("settled", settle.settled());
                        json.addProperty("settleMillis", settle.settleMillis());
                        if (!settle.settled()) {
                            json.addProperty("blocker", settle.blocker());
                        }
                    }
                    return json;
                });
        table.register("/screen/hud",
                "What the HUD shows right now: the current title and subtitle, the action bar text and the held-item"
                        + " name popup (each with remaining seconds, only while visible), the hotbar with the"
                        + " selected slot, health/absorption/food/armor/air/xp level, and the status effects with"
                        + " remaining seconds.",
                JsonSchema.empty(), true, request -> ClientThread.call(() -> HudReader.read(minecraft)));
    }

    private static JsonObject takeScreenshot(
            Minecraft minecraft,
            ImageResample.@Nullable Rectangle requestedCrop,
            int maxWidth,
            String format,
            float quality) {
        ImageResample.Frame full = FrameCapture.capture(minecraft);
        ImageResample.Frame result = full;
        if (requestedCrop != null) {
            result = ImageResample.crop(
                    full, ImageResample.clampRectangle(requestedCrop, full.width(), full.height()));
        }
        result = ImageResample.downscaleToWidth(result, maxWidth);
        Path directory = minecraft.gameDirectory.toPath().resolve("agent-client");
        Path file = directory.resolve(
                ScreenshotRetention.FILE_PREFIX + System.currentTimeMillis() + (format.equals("png") ? ".png" : ".jpg"));
        try {
            Files.createDirectories(directory);
            if (format.equals("png")) {
                FrameEncoder.writePng(result, file);
            } else {
                FrameEncoder.writeJpeg(result, file, quality);
            }
            ScreenshotRetention.keepNewest(directory, RETAINED_FILES);
        } catch (IOException exception) {
            throw new IllegalStateException("could not write screenshot: " + exception.getMessage(), exception);
        }
        JsonObject json = new JsonObject();
        json.addProperty("imagePath", file.toAbsolutePath().toString());
        json.addProperty("width", result.width());
        json.addProperty("height", result.height());
        json.addProperty("sourceWidth", full.width());
        json.addProperty("sourceHeight", full.height());
        return json;
    }
}
