package com.pikselblok.pikselagent.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RecordingSettingsTest {
    @Test
    void cropIsClampedIntoTheFrame() {
        RecordingSettings.FrameRectangle inside = new RecordingSettings.FrameRectangle(10, 20, 100, 50);
        assertEquals(inside, inside.clampTo(1920, 1080));
        assertEquals(new RecordingSettings.FrameRectangle(1900, 1000, 20, 80),
                new RecordingSettings.FrameRectangle(1900, 1000, 500, 500).clampTo(1920, 1080));
        assertEquals(new RecordingSettings.FrameRectangle(1919, 1079, 1, 1),
                new RecordingSettings.FrameRectangle(5000, 5000, 10, 10).clampTo(1920, 1080));
        assertEquals(new RecordingSettings.FrameRectangle(0, 0, 1920, 1080),
                new RecordingSettings.FrameRectangle(0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE).clampTo(1920, 1080));
    }

    @Test
    void scaledSizeRoundsAndNeverDropsBelowOnePixel() {
        assertEquals(960, RecordingSettings.scaledSize(1920, 2.0));
        assertEquals(640, RecordingSettings.scaledSize(1921, 3.0));
        assertEquals(641, RecordingSettings.scaledSize(1922, 3.0));
        assertEquals(1, RecordingSettings.scaledSize(3, 16.0));
    }
}
