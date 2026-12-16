package com.pikselblok.pikselagent.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/** Reads the rendered frame back from the GPU. */
final class FrameCapture {
    private FrameCapture() {}

    /** Pixels are ABGR with opaque alpha, the order NativeImage uses. Call from an HTTP worker thread. */
    static ImageResample.Frame capture(Minecraft minecraft) {
        CompletableFuture<ImageResample.Frame> captured = new CompletableFuture<>();
        ClientThread.call(() -> {
            Screenshot.takeScreenshot(GameVersionBridge.mainRenderTarget(minecraft), image -> {
                try (NativeImage ownedImage = image) {
                    int[] pixels = ownedImage.getPixelsABGR();
                    for (int index = 0; index < pixels.length; index++) {
                        pixels[index] |= 0xFF000000;
                    }
                    captured.complete(new ImageResample.Frame(ownedImage.getWidth(), ownedImage.getHeight(), pixels));
                } catch (RuntimeException exception) {
                    captured.completeExceptionally(exception);
                }
            });
            return null;
        });
        return ClientThread.await(captured);
    }
}
