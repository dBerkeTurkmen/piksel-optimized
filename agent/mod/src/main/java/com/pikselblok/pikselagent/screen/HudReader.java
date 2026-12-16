package com.pikselblok.pikselagent.screen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.inventory.ItemStackJson;
import com.pikselblok.pikselagent.screen.mixin.HudAccessor;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** Builds the JSON of {@code /screen/hud}. Client thread only. */
final class HudReader {
    static final int TICKS_PER_SECOND = 20;

    private HudReader() {}

    static JsonObject read(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            throw new IllegalStateException("not in a world");
        }
        HudAccessor hud = GameVersionBridge.hudAccessor(minecraft);
        JsonObject json = new JsonObject();
        json.addProperty("hidden", GameVersionBridge.isHudHidden(minecraft));
        json.add("title", titleJson(hud));
        json.add("actionBar", actionBarJson(hud));
        json.add("heldItemTooltip", heldItemJson(hud));
        json.add("hotbar", hotbarJson(player));
        json.add("stats", statsJson(player));
        json.add("effects", effectsJson(player));
        return json;
    }

    private static JsonObject titleJson(HudAccessor hud) {
        JsonObject json = new JsonObject();
        int remainingTicks = hud.pikselblok$titleTime();
        Component title = hud.pikselblok$title();
        Component subtitle = hud.pikselblok$subtitle();
        boolean visible = remainingTicks > 0 && (title != null || subtitle != null);
        json.addProperty("visible", visible);
        if (visible) {
            json.addProperty("text", textOf(title));
            json.addProperty("subtitle", textOf(subtitle));
            json.addProperty("remainingSeconds", remainingTicks / (double) TICKS_PER_SECOND);
            json.addProperty("fadeInSeconds", hud.pikselblok$titleFadeInTime() / (double) TICKS_PER_SECOND);
            json.addProperty("staySeconds", hud.pikselblok$titleStayTime() / (double) TICKS_PER_SECOND);
            json.addProperty("fadeOutSeconds", hud.pikselblok$titleFadeOutTime() / (double) TICKS_PER_SECOND);
        }
        return json;
    }

    private static JsonObject actionBarJson(HudAccessor hud) {
        JsonObject json = new JsonObject();
        int remainingTicks = hud.pikselblok$overlayMessageTime();
        Component message = hud.pikselblok$overlayMessage();
        boolean visible = remainingTicks > 0 && message != null;
        json.addProperty("visible", visible);
        if (visible) {
            json.addProperty("text", textOf(message));
            json.addProperty("remainingSeconds", remainingTicks / (double) TICKS_PER_SECOND);
        }
        return json;
    }

    private static JsonObject heldItemJson(HudAccessor hud) {
        JsonObject json = new JsonObject();
        int remainingTicks = hud.pikselblok$toolHighlightTimer();
        boolean visible = remainingTicks > 0 && !hud.pikselblok$lastToolHighlight().isEmpty();
        json.addProperty("visible", visible);
        if (visible) {
            json.addProperty("text", hud.pikselblok$lastToolHighlight().getHoverName().getString());
            json.addProperty("remainingSeconds", remainingTicks / (double) TICKS_PER_SECOND);
        }
        return json;
    }

    private static JsonObject hotbarJson(LocalPlayer player) {
        Inventory inventory = player.getInventory();
        JsonObject json = new JsonObject();
        json.addProperty("selectedSlot", inventory.getSelectedSlot());
        JsonArray slots = new JsonArray();
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            JsonObject entry = ItemStackJson.of(inventory.getItem(slot));
            entry.addProperty("slot", slot);
            slots.add(entry);
        }
        json.add("slots", slots);
        return json;
    }

    private static JsonObject statsJson(LocalPlayer player) {
        JsonObject json = new JsonObject();
        json.addProperty("health", player.getHealth());
        json.addProperty("maxHealth", player.getMaxHealth());
        json.addProperty("absorption", player.getAbsorptionAmount());
        json.addProperty("food", player.getFoodData().getFoodLevel());
        json.addProperty("saturation", player.getFoodData().getSaturationLevel());
        json.addProperty("armor", player.getArmorValue());
        json.addProperty("air", player.getAirSupply());
        json.addProperty("maxAir", player.getMaxAirSupply());
        json.addProperty("xpLevel", player.experienceLevel);
        json.addProperty("xpProgress", player.experienceProgress);
        return json;
    }

    private static JsonArray effectsJson(LocalPlayer player) {
        JsonArray effects = new JsonArray();
        for (MobEffectInstance effect : player.getActiveEffects()) {
            JsonObject json = new JsonObject();
            json.addProperty("id", effect.getEffect().getRegisteredName());
            json.addProperty("amplifier", effect.getAmplifier());
            json.addProperty("infinite", effect.isInfiniteDuration());
            if (!effect.isInfiniteDuration()) {
                json.addProperty("remainingSeconds", effect.getDuration() / (double) TICKS_PER_SECOND);
            }
            json.addProperty("ambient", effect.isAmbient());
            effects.add(json);
        }
        return effects;
    }

    private static String textOf(@Nullable Component component) {
        return component == null ? "" : component.getString();
    }
}
