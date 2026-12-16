package com.pikselblok.pikseloptimized;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/** 26.x: the current screen lives in Minecraft.gui. The 1.21.11 build has its own copy using Minecraft itself. */
public final class VersionedScreens {
    private VersionedScreens() {}

    public static @Nullable Screen currentScreen(Minecraft minecraft) {
        return minecraft.gui.screen();
    }

    public static void setScreen(Minecraft minecraft, @Nullable Screen screen) {
        minecraft.gui.setScreen(screen);
    }
}
