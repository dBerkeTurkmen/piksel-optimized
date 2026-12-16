package com.pikselblok.pikselagent.screen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Keeps the screenshot folder from growing: only the newest files stay. */
final class ScreenshotRetention {
    static final String FILE_PREFIX = "screenshot-";

    private ScreenshotRetention() {}

    static void keepNewest(Path directory, int keepCount) throws IOException {
        List<Path> files;
        try (Stream<Path> listing = Files.list(directory)) {
            files = listing
                    .filter(path -> path.getFileName().toString().startsWith(FILE_PREFIX))
                    .sorted(Comparator.comparing(ScreenshotRetention::modifiedMillis)
                            .thenComparing(path -> path.getFileName().toString())
                            .reversed())
                    .toList();
        }
        for (Path stale : files.stream().skip(keepCount).toList()) {
            Files.deleteIfExists(stale);
        }
    }

    private static long modifiedMillis(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException exception) {
            return 0;
        }
    }
}
