package com.pikselblok.pikselagent.reflex;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;

/** Presses respawn on the death screen and logs where the player died, so the planner can go back for its items. */
final class AutoRespawnReflex {
    // Lets the server's death message and drops arrive before the screen goes away.
    private static final int DELAY_TICKS = 20;

    private final ReflexLog log;
    private boolean enabled;
    private int deathScreenTicks;

    AutoRespawnReflex(ReflexLog log) {
        this.log = log;
    }

    void configure(boolean enable) {
        enabled = enable;
    }

    JsonObject settings() {
        JsonObject json = new JsonObject();
        json.addProperty("enabled", enabled);
        return json;
    }

    void onEndTick(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (!enabled || player == null || !(GameVersionBridge.currentScreen(minecraft) instanceof DeathScreen)) {
            deathScreenTicks = 0;
            return;
        }
        if (++deathScreenTicks < DELAY_TICKS) {
            return;
        }
        deathScreenTicks = 0;
        log.add("died at " + player.blockPosition().toShortString() + " in "
                + player.level().dimension().identifier() + "; respawned");
        player.respawn();
        GameVersionBridge.setScreen(minecraft, null);
    }
}
