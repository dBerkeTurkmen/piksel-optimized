package com.pikselblok.pikseloptimized;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/** 1.21.11 copy of the 26.x class: here the current screen is still a field of Minecraft. */
public final class VersionedScreens {
    private VersionedScreens() {}

    public static @Nullable Screen currentScreen(Minecraft minecraft) {
        return minecraft.screen;
    }

    public static void setScreen(Minecraft minecraft, @Nullable Screen screen) {
        minecraft.setScreen(screen);
    }
}
