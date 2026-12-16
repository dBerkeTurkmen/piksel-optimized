package com.pikselblok.pikseloptimized;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;

/**
 * Decides when opening the vanilla multiplayer screen gets the browser instead (OpenServerBrowserMixin). The one the
 * "Classic list" button opens stays vanilla, also when its own dialogs return to it.
 */
public final class VanillaServerList {
    private static final Set<Screen> ALLOWED = Collections.newSetFromMap(new WeakHashMap<>());

    private VanillaServerList() {}

    static void allow(JoinMultiplayerScreen screen) {
        ALLOWED.add(screen);
    }

    public static boolean isAllowed(Screen screen) {
        return ALLOWED.contains(screen);
    }
}
