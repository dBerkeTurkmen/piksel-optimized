package com.pikselblok.pikselagent.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;

/** Fails with a clear message when no world is loaded. Client thread only. */
final class WorldAccess {
    private WorldAccess() {}

    static ClientLevel requireLevel(Minecraft minecraft) {
        ClientLevel level = minecraft.level;
        if (level == null) {
            throw new IllegalStateException("not in a world");
        }
        return level;
    }

    static LocalPlayer requirePlayer(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            throw new IllegalStateException("not in a world");
        }
        return player;
    }
}
