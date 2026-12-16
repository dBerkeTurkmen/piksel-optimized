package com.pikselblok.pikselagent.screen;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/** Writes frames as PNG (through NativeImage, no AWT) or JPEG (through ImageIO). */
final class FrameEncoder {
    private FrameEncoder() {}

    static void writePng(ImageResample.Frame frame, Path file) throws IOException {
        try (NativeImage image = new NativeImage(frame.width(), frame.height(), false)) {
            for (int row = 0; row < frame.height(); row++) {
                for (int column = 0; column < frame.width(); column++) {
                    image.setPixelABGR(column, row, frame.pixels()[row * frame.width() + column]);
                }
            }
            image.writeToFile(file);
        }
    }

    static void writeJpeg(ImageResample.Frame frame, Path file, float quality) throws IOException {
        BufferedImage image = new BufferedImage(frame.width(), frame.height(), BufferedImage.TYPE_INT_RGB);
        for (int row = 0; row < frame.height(); row++) {
            for (int column = 0; column < frame.width(); column++) {
                int abgr = frame.pixels()[row * frame.width() + column];
                int rgb = ((abgr & 0xFF) << 16) | (abgr & 0xFF00) | ((abgr >>> 16) & 0xFF);
                image.setRGB(column, row, rgb);
            }
        }
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam parameters = writer.getDefaultWriteParam();
        parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        parameters.setCompressionQuality(quality);
        try (ImageOutputStream output = ImageIO.createImageOutputStream(Files.newOutputStream(file))) {
            writer.setOutput(output);
            writer.write(null, new IIOImage(image, null, null), parameters);
        } finally {
            writer.dispose();
        }
    }
}
