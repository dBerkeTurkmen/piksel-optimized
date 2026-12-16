package com.pikselblok.pikseloptimized;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.server.packs.resources.IoSupplier;

public final class PikselOptimizedBranding {
    public static final String NAME = "Piksel Optimized";
    private static final int[] ICON_SIZES = {16, 32, 48, 128, 256};

    private PikselOptimizedBranding() {}

    /** "Minecraft* 26.3 - Multiplayer" becomes "Piksel Optimized 26.3 - Multiplayer". */
    public static String windowTitle(String vanillaTitle) {
        return vanillaTitle.replaceFirst("^Minecraft\\*?", NAME);
    }

    public static List<IoSupplier<InputStream>> windowIcons() {
        return IntStream.of(ICON_SIZES)
                .mapToObj(size -> (IoSupplier<InputStream>) () -> openIcon(size))
                .toList();
    }

    private static InputStream openIcon(int size) throws FileNotFoundException {
        String path = "/assets/piksel-optimized/icons/icon_" + size + ".png";
        InputStream stream = PikselOptimizedBranding.class.getResourceAsStream(path);
        if (stream == null) {
            throw new FileNotFoundException(path);
        }
        return stream;
    }
}
