package com.pikselblok.pikselagent.packets;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Packet injection is off unless the user opts in on disk; the file is read on every call so no restart is needed. */
final class PacketSendGate {
    static final String ALLOW_PROPERTY = "allowPacketSend";

    private PacketSendGate() {}

    static Path defaultPropertiesFile() {
        return Path.of(System.getProperty("user.home"), ".pikselblok", "agent-client.properties");
    }

    static boolean isPacketSendAllowed(Path propertiesFile) {
        if (!Files.isRegularFile(propertiesFile)) {
            return false;
        }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(propertiesFile, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException exception) {
            throw new UncheckedIOException("could not read " + propertiesFile, exception);
        }
        return "true".equalsIgnoreCase(properties.getProperty(ALLOW_PROPERTY, "").strip());
    }

    static void requirePacketSendAllowed(Path propertiesFile) {
        if (!isPacketSendAllowed(propertiesFile)) {
            throw new IllegalStateException("packet sending is disabled. To enable it, add the line "
                    + ALLOW_PROPERTY + "=true to " + propertiesFile.toAbsolutePath()
                    + " (create the file if it does not exist; it is re-read on every call, no restart needed)."
                    + " Warning: server anticheats may detect, kick or ban for injected or replayed packets.");
        }
    }
}
