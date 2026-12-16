package com.pikselblok.pikseloptimized;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * One servers.dat for every Prism instance, so a server added or removed in one shows up in all of them.
 * Vanilla reads the list again each time the multiplayer screen opens.
 */
public final class SharedServerList {
    public static final Path DIRECTORY =
            Path.of(System.getProperty("user.home"), ".pikselblok", "shared-server-list");
    private static final String FILE_NAME = "servers.dat";

    /** Main thread only: modification time of the shared file after our own last load or save. */
    private static long knownModifiedMillis;

    private SharedServerList() {}

    /** Seeds the shared file from this instance's own list the first time any instance runs this mod. */
    public static Path directory(File gameDirectory) {
        Path shared = DIRECTORY.resolve(FILE_NAME);
        try {
            if (Files.notExists(shared)) {
                Files.createDirectories(DIRECTORY);
                Path own = gameDirectory.toPath().resolve(FILE_NAME);
                if (Files.exists(own)) {
                    Files.copy(own, shared);
                }
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return DIRECTORY;
    }

    public static void rememberModifiedTime() {
        knownModifiedMillis = modifiedMillis();
    }

    /** True when another running instance saved the list after we last loaded or saved it. */
    public static boolean changedByAnotherClient() {
        return modifiedMillis() != knownModifiedMillis;
    }

    private static long modifiedMillis() {
        try {
            return Files.getLastModifiedTime(DIRECTORY.resolve(FILE_NAME)).toMillis();
        } catch (IOException exception) {
            return 0;
        }
    }
}
