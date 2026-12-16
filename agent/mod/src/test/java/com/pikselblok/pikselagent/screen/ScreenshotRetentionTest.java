package com.pikselblok.pikselagent.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScreenshotRetentionTest {
    @TempDir
    Path directory;

    private void createScreenshot(String name, long modifiedMillis) throws IOException {
        Path file = Files.createFile(directory.resolve(name));
        Files.setLastModifiedTime(file, FileTime.fromMillis(modifiedMillis));
    }

    @Test
    void deletesOnlyTheOldestScreenshots() throws IOException {
        createScreenshot("screenshot-1.png", 1000);
        createScreenshot("screenshot-2.jpg", 2000);
        createScreenshot("screenshot-3.png", 3000);
        createScreenshot("notes.txt", 0);

        ScreenshotRetention.keepNewest(directory, 2);

        try (Stream<Path> remaining = Files.list(directory)) {
            List<String> names = remaining.map(path -> path.getFileName().toString()).sorted().toList();
            assertEquals(List.of("notes.txt", "screenshot-2.jpg", "screenshot-3.png"), names);
        }
    }

    @Test
    void leavesEverythingWhenUnderTheLimit() throws IOException {
        createScreenshot("screenshot-1.png", 1000);
        ScreenshotRetention.keepNewest(directory, 50);
        assertTrue(Files.exists(directory.resolve("screenshot-1.png")));
    }
}
