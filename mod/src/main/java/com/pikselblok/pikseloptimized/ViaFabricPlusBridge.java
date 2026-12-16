package com.pikselblok.pikseloptimized;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.api.protocoltranslator.ProtocolTranslation;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.protocol.version.VersionType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import org.jspecify.annotations.Nullable;

/**
 * Every ViaFabricPlus call lives here; callers check isLoaded() first, except for the methods that check it
 * themselves. Main thread only.
 */
final class ViaFabricPlusBridge {
    private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("viafabricplus");
    private static boolean autoDetectApplied;
    private static @Nullable MinecraftVersion newestVersion;

    private ViaFabricPlusBridge() {}

    // ViaFabricPlus 5.2.0 cannot restore Auto Detect from its settings (ProtocolVersion.getClosest knows no such
    // version) and starts on the native version. Its own entrypoints run before it applies the saved version, so this
    // runs when the server list opens or the first join starts. A deliberately chosen older version is left alone.
    static void startOnAutoDetectOnce() {
        if (autoDetectApplied) {
            return;
        }
        autoDetectApplied = true;
        ProtocolTranslation translation = ViaFabricPlus.api().protocolTranslation();
        if (translation.targetVersion().getVersion() == SharedConstants.getProtocolVersion()) {
            translation.setTargetVersion(ProtocolTranslation.AUTO_DETECT_VERSION);
        }
    }

    static boolean hasForcedVersion(ServerData server) {
        return ViaFabricPlus.api().protocolTranslation().serverVersion(server) != null;
    }

    static void forceVersion(ServerData server, String versionName) {
        ViaFabricPlus.api().protocolTranslation().setServerVersion(server, ProtocolVersion.getClosest(versionName));
    }

    static boolean isLoaded() {
        return LOADED;
    }

    /** The newest release ViaFabricPlus can speak, or null without ViaFabricPlus. */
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
        ViaFabricPlus.api().screens().openViaFabricPlusScreen(parent);
    }
}
