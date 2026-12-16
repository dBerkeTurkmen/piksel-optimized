package com.pikselblok.pikselagent.screen;

import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.minecraft.client.player.LocalPlayer;

/**
 * Render-completion signals read from Sodium, which replaces the vanilla section renderer (the vanilla
 * {@code visibleSections} list stays empty with it). Only touch this class after checking that Sodium is loaded.
 */
final class SodiumRendererSignals {
    private SodiumRendererSignals() {}

    /** Names the first unsatisfied signal, or an empty string when the terrain around the player is drawn. */
    static String blocker(LocalPlayer player) {
        SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
        if (renderer == null) {
            return "sodium renderer not created";
        }
        // The camera's own section is the root of Sodium's visibility search, so it is built only once the renderer
        // has reacted to the new position; sections of the old position cannot satisfy this.
        if (!renderer.isSectionReady(player.getBlockX() >> 4, player.getBlockY() >> 4, player.getBlockZ() >> 4)) {
            return "sodium has not built the camera section";
        }
        if (!renderer.isTerrainRenderComplete()) {
            return "sodium build queue not empty";
        }
        return "";
    }

    static int visibleSectionCount() {
        SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
        return renderer == null ? 0 : renderer.getVisibleChunkCount();
    }
}
