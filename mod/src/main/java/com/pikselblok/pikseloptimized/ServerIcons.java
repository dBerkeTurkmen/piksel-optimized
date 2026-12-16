package com.pikselblok.pikseloptimized;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Icon textures of one open browser screen, uploaded on first draw. Vanilla built a texture for every listed server when
 * the screen opened; with ~400 servers that was most of the opening time. Main thread only; close() on screen exit.
 */
final class ServerIcons implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger("piksel-optimized");

    private static final class LoadedIcon {
        final FaviconTexture texture;
        byte @Nullable [] uploadedBytes;

        LoadedIcon(FaviconTexture texture) {
            this.texture = texture;
        }
    }

    private final Map<String, LoadedIcon> icons = new HashMap<>();

    Identifier texture(ServerData server) {
        String key = ServerBrowser.key(server);
        LoadedIcon icon = icons.computeIfAbsent(
                key, ignored -> new LoadedIcon(FaviconTexture.forServer(Minecraft.getInstance().getTextureManager(), server.ip)));
        byte[] bytes = server.getIconBytes();
        if (bytes == null) {
            bytes = ServerIconCache.load(key);
            // Set on the server too, so the next ping sees an unchanged icon and does not rewrite servers.dat.
            server.setIconBytes(bytes);
        }
        if (bytes != null && !Arrays.equals(bytes, icon.uploadedBytes)) {
            icon.uploadedBytes = bytes;
            try {
                icon.texture.upload(NativeImage.read(bytes));
            } catch (Exception exception) {
                LOGGER.warn("Invalid icon for server {} ({})", server.name, server.ip, exception);
            }
        }
        return icon.texture.textureLocation();
    }

    @Override
    public void close() {
        icons.values().forEach(icon -> icon.texture.close());
        icons.clear();
    }
}
