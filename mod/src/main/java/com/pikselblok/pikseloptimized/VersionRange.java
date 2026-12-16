package com.pikselblok.pikseloptimized;

import java.util.regex.Matcher;
import org.jspecify.annotations.Nullable;

/**
 * The versions a server accepts, read from the version text of its status answer: proxies send "Velocity 1.7.2-26.4"
 * or "1.8.x-26.x", plain servers "Paper 1.21.4". The lowest and highest number in the text make the range.
 */
public record VersionRange(MinecraftVersion lowest, MinecraftVersion highest) {
    public static @Nullable VersionRange parse(String versionText) {
        Matcher matcher = MinecraftVersion.VERSION.matcher(versionText);
        MinecraftVersion lowest = null;
        MinecraftVersion highest = null;
        while (matcher.find()) {
            MinecraftVersion asLowest = MinecraftVersion.fromMatch(matcher, false);
            MinecraftVersion asHighest = MinecraftVersion.fromMatch(matcher, true);
            if (lowest == null || asLowest.compareTo(lowest) < 0) {
                lowest = asLowest;
            }
            if (highest == null || asHighest.compareTo(highest) > 0) {
                highest = asHighest;
            }
        }
        return lowest == null || highest == null ? null : new VersionRange(lowest, highest);
    }

    /**
     * Whether a client can join: with ViaFabricPlus it speaks every version up to its newest one, so the server only
     * has to accept something at or below that; without it the server has to accept the client's own version.
     */
    public boolean acceptsClient(MinecraftVersion nativeVersion, @Nullable MinecraftVersion newestTranslatedVersion) {
        if (newestTranslatedVersion != null) {
            return lowest.compareTo(newestTranslatedVersion) <= 0;
        }
        // "1.8-1.21" names a minor release line; the server takes its patch releases too (1.21.11).
        MinecraftVersion highestPatch = highest.patch() == 0
                ? new MinecraftVersion(highest.major(), highest.minor(), MinecraftVersion.ANY_PATCH)
                : highest;
        return lowest.compareTo(nativeVersion) <= 0 && highestPatch.compareTo(nativeVersion) >= 0;
    }

    @Override
    public String toString() {
        return lowest.equals(highest) ? lowest.toString() : lowest + "–" + highest;
    }
}
