package com.pikselblok.pikseloptimized;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.protocol.version.VersionType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import org.jspecify.annotations.Nullable;

/**
 * 1.21.11 copy for ViaFabricPlus 4.4 (older API). The protocol fallback does nothing here: it works around 26.4-only
 * breakage, and ViaFabricPlus 4.4 cannot speak 26.3 at all. Reporting every server as already pinned keeps
 * ProtocolFallback from ever pinning one.
 */
final class ViaFabricPlusBridge {
    private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("viafabricplus");
    private static @Nullable MinecraftVersion newestVersion;

    private ViaFabricPlusBridge() {}

    static void startOnAutoDetectOnce() {}

    static boolean hasForcedVersion(ServerData server) {
        return true;
    }

    static void forceVersion(ServerData server, String versionName) {}

    static boolean isLoaded() {
        return LOADED;
    }

    /** The newest release ViaFabricPlus can speak (26.2 for 4.4.15), or null without ViaFabricPlus. */
    static @Nullable MinecraftVersion newestVersionIfLoaded() {
        if (!LOADED) {
            return null;
        }
        if (newestVersion == null) {
            ProtocolVersion newest = null;
            for (ProtocolVersion version : ProtocolVersion.getProtocols()) {
                if (version.getVersionType() == VersionType.RELEASE && (newest == null || version.newerThan(newest))) {
                    newest = version;
                }
            }
            // A protocol shared by several releases is named like "1.21.9-1.21.10".
            VersionRange names = newest == null ? null : VersionRange.parse(newest.getName());
            newestVersion = names == null ? ServerBrowser.NATIVE_VERSION : names.highest();
        }
        return newestVersion;
    }

    static void openScreen(Screen parent) {
        ViaFabricPlus.getImpl().openProtocolSelectionScreen(parent);
    }
}
