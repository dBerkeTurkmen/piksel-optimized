package com.pikselblok.pikseloptimized.mixin;

import com.pikselblok.pikseloptimized.VanillaServerList;
import com.pikselblok.pikseloptimized.VersionedServerBrowserScreen;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Every way into the multiplayer screen (title screen, disconnect screen, other mods) ends in setScreen, so swapping
 * there catches all of them. 26.x: setScreen is on Gui; the 1.21.11 build has its own copy for Minecraft.setScreen.
 */
@Mixin(Gui.class)
abstract class OpenServerBrowserMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private @Nullable Screen serverBrowser$openBrowserInstead(@Nullable Screen screen) {
        if (screen instanceof JoinMultiplayerScreen vanilla && !VanillaServerList.isAllowed(vanilla)) {
            return new VersionedServerBrowserScreen(((JoinMultiplayerScreenAccessor) vanilla).serverBrowser$lastScreen());
        }
        return screen;
    }
}
