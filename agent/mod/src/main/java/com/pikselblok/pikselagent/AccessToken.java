package com.pikselblok.pikselagent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Bearer token every request must carry, so other local programs cannot drive the client. Kept in
 * {@code ~/.pikselblok/agent-client-<port>.token} and reused across restarts, so the MCP bridge needs no restart.
 */
public final class AccessToken {
    private final byte[] tokenBytes;

    private AccessToken(String token) {
        this.tokenBytes = token.getBytes(StandardCharsets.UTF_8);
    }

    public static Path tokenFile(int port) {
        return Path.of(System.getProperty("user.home"), ".pikselblok", "agent-client-" + port + ".token");
    }

    static AccessToken loadOrCreate(int port) {
        Path file = tokenFile(port);
        try {
            if (Files.exists(file)) {
                String existing = Files.readString(file, StandardCharsets.UTF_8).strip();
                if (!existing.isEmpty()) {
                    return new AccessToken(existing);
                }
            }
            byte[] random = new byte[24];
            new SecureRandom().nextBytes(random);
            String token = HexFormat.of().formatHex(random);
            Files.createDirectories(file.getParent());
            Files.writeString(file, token, StandardCharsets.UTF_8);
            return new AccessToken(token);
        } catch (IOException exception) {
            throw new UncheckedIOException("could not read or write " + file, exception);
        }
    }

    boolean matchesAuthorizationHeader(String header) {
        String prefix = "Bearer ";
        if (header == null || !header.startsWith(prefix)) {
            return false;
        }
        return MessageDigest.isEqual(tokenBytes, header.substring(prefix.length()).strip().getBytes(StandardCharsets.UTF_8));
    }
}
