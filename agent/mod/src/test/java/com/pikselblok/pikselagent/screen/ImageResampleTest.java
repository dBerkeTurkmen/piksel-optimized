package com.pikselblok.pikselagent.screen;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pikselblok.pikselagent.screen.ImageResample.Frame;
import com.pikselblok.pikselagent.screen.ImageResample.Rectangle;
import org.junit.jupiter.api.Test;

class ImageResampleTest {
    private static Frame numberedFrame(int width, int height) {
        int[] pixels = new int[width * height];
        for (int index = 0; index < pixels.length; index++) {
            pixels[index] = index;
        }
        return new Frame(width, height, pixels);
    }

    @Test
    void cropCopiesTheRectangle() {
        Frame cropped = ImageResample.crop(numberedFrame(4, 3), new Rectangle(1, 1, 2, 2));
        assertEquals(2, cropped.width());
        assertEquals(2, cropped.height());
        assertArrayEquals(new int[] {5, 6, 9, 10}, cropped.pixels());
    }

    @Test
    void clampKeepsTheRectangleInsideTheFrame() {
        assertEquals(new Rectangle(2, 1, 2, 2),
                ImageResample.clampRectangle(new Rectangle(2, 1, 100, Integer.MAX_VALUE), 4, 3));
    }

    @Test
    void clampRejectsOriginOutsideAndEmptySize() {
        assertThrows(IllegalArgumentException.class,
                () -> ImageResample.clampRectangle(new Rectangle(4, 0, 1, 1), 4, 3));
        assertThrows(IllegalArgumentException.class,
                () -> ImageResample.clampRectangle(new Rectangle(0, 0, 0, 1), 4, 3));
    }

    @Test
    void downscaleAveragesBlocksPerChannel() {
        int[] pixels = {0x00000010, 0x00000030, 0x00000050, 0x00000070};
        Frame scaled = ImageResample.downscaleToWidth(new Frame(4, 1, pixels), 2);
        assertEquals(2, scaled.width());
        assertEquals(1, scaled.height());
        assertArrayEquals(new int[] {0x00000020, 0x00000060}, scaled.pixels());
    }

    @Test
    void downscaleKeepsAspectRatio() {
        Frame scaled = ImageResample.downscaleToWidth(numberedFrame(8, 4), 4);
        assertEquals(4, scaled.width());
        assertEquals(2, scaled.height());
        assertEquals(8, scaled.pixels().length);
    }

    @Test
    void smallerFramesAreNeverUpscaled() {
        Frame frame = numberedFrame(4, 3);
        assertSame(frame, ImageResample.downscaleToWidth(frame, 1280));
    }

    @Test
    void scaledHeightNeverDropsBelowOne() {
        assertEquals(1, ImageResample.scaledHeight(1000, 1, 10));
    }
}
