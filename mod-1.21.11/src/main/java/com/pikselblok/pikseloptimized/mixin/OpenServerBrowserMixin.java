package com.pikselblok.pikseloptimized.mixin;

import com.pikselblok.pikseloptimized.VanillaServerList;
import com.pikselblok.pikseloptimized.VersionedServerBrowserScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** 1.21.11 copy of the 26.x mixin: setScreen is still on Minecraft. */
@Mixin(Minecraft.class)
abstract class OpenServerBrowserMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private @Nullable Screen serverBrowser$openBrowserInstead(@Nullable Screen screen) {
        if (screen instanceof JoinMultiplayerScreen vanilla && !VanillaServerList.isAllowed(vanilla)) {
            return new VersionedServerBrowserScreen(((JoinMultiplayerScreenAccessor) vanilla).serverBrowser$lastScreen());
        }
        return screen;
    }
}
