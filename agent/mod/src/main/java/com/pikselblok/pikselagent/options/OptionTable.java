package com.pikselblok.pikselagent.options;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.sounds.SoundSource;
import org.jspecify.annotations.Nullable;

/**
 * Every option the API exposes, keyed like options.txt. Written out per accessor because Options has no public
 * visitor. Options that exist in only some releases (touchscreen, raw mouse input, graphics backend...) are left out
 * so one table compiles for every edition.
 */
final class OptionTable {
    private static final String VIDEO = "video";
    private static final String SOUND = "sound";
    private static final String CONTROLS = "controls";
    private static final String CHAT = "chat";
    private static final String ACCESSIBILITY = "accessibility";

    private final Map<String, OptionEntry> entriesByKey = new LinkedHashMap<>();

    OptionTable(Options options) {
        addVideo(options);
        addSound(options);
        addControls(options);
        addChat(options);
        addAccessibility(options);
    }

    List<OptionEntry> all() {
        return new ArrayList<>(entriesByKey.values());
    }

    @Nullable OptionEntry find(String key) {
        return entriesByKey.get(key);
    }

    private void addVideo(Options options) {
        add("renderDistance", VIDEO, options.renderDistance());
        add("simulationDistance", VIDEO, options.simulationDistance());
        add("entityDistanceScaling", VIDEO, options.entityDistanceScaling());
        add("fov", VIDEO, options.fov());
        add("gamma", VIDEO, options.gamma());
        add("guiScale", VIDEO, options.guiScale());
        add("maxFps", VIDEO, options.framerateLimit());
        add("enableVsync", VIDEO, options.enableVsync());
        add("fullscreen", VIDEO, options.fullscreen());
        add("graphicsPreset", VIDEO, options.graphicsPreset());
        add("renderClouds", VIDEO, options.cloudStatus());
        add("cloudRange", VIDEO, options.cloudRange());
        add("weatherRadius", VIDEO, options.weatherRadius());
        add("particles", VIDEO, options.particles());
        add("ao", VIDEO, options.ambientOcclusion());
        add("biomeBlendRadius", VIDEO, options.biomeBlendRadius());
        add("entityShadows", VIDEO, options.entityShadows());
        add("vignette", VIDEO, options.vignette());
        add("cutoutLeaves", VIDEO, options.cutoutLeaves());
        add("improvedTransparency", VIDEO, options.improvedTransparency());
        add("mipmapLevels", VIDEO, options.mipmapLevels());
        add("textureFiltering", VIDEO, options.textureFiltering());
        add("maxAnisotropyBit", VIDEO, options.maxAnisotropyBit());
        add("chunkSectionFadeInTime", VIDEO, options.chunkSectionFadeInTime());
        add("prioritizeChunkUpdates", VIDEO, options.prioritizeChunkUpdates());
        add("inactivityFpsLimit", VIDEO, options.inactivityFpsLimit());
        add("attackIndicator", VIDEO, options.attackIndicator());
        add("bobView", VIDEO, options.bobView());
        add("screenEffectScale", VIDEO, options.screenEffectScale());
        add("fovEffectScale", VIDEO, options.fovEffectScale());
        add("darknessEffectScale", VIDEO, options.darknessEffectScale());
        add("glintSpeed", VIDEO, options.glintSpeed());
        add("glintStrength", VIDEO, options.glintStrength());
        add("damageTiltStrength", VIDEO, options.damageTiltStrength());
        add("menuBackgroundBlurriness", VIDEO, options.menuBackgroundBlurriness());
        add("reducedDebugInfo", VIDEO, options.reducedDebugInfo());
    }

    private void addSound(Options options) {
        for (SoundSource source : SoundSource.values()) {
            add("soundCategory_" + source.getName(), SOUND, options.getSoundSourceOptionInstance(source));
        }
        add("soundDevice", SOUND, options.soundDevice());
        add("showSubtitles", SOUND, options.showSubtitles());
        add("directionalAudio", SOUND, options.directionalAudio());
        add("musicFrequency", SOUND, options.musicFrequency());
        add("musicToast", SOUND, options.musicToast());
    }

    private void addControls(Options options) {
        add("mouseSensitivity", CONTROLS, options.sensitivity());
        add("invertXMouse", CONTROLS, options.invertMouseX());
        add("invertYMouse", CONTROLS, options.invertMouseY());
        add("mouseWheelSensitivity", CONTROLS, options.mouseWheelSensitivity());
        add("discrete_mouse_scroll", CONTROLS, options.discreteMouseScroll());
        add("toggleCrouch", CONTROLS, options.toggleCrouch());
        add("toggleSprint", CONTROLS, options.toggleSprint());
        add("toggleAttack", CONTROLS, options.toggleAttack());
        add("toggleUse", CONTROLS, options.toggleUse());
        add("sprintWindow", CONTROLS, options.sprintWindow());
        add("autoJump", CONTROLS, options.autoJump());
        add("allowCursorChanges", CONTROLS, options.allowCursorChanges());
        add("rotateWithMinecart", CONTROLS, options.rotateWithMinecart());
        add("operatorItemsTab", CONTROLS, options.operatorItemsTab());
        addEntry(new BooleanFieldOptionEntry(
                "pauseOnLostFocus", CONTROLS, () -> options.pauseOnLostFocus, value -> options.pauseOnLostFocus = value));
    }

    private void addChat(Options options) {
        add("chatVisibility", CHAT, options.chatVisibility());
        add("chatOpacity", CHAT, options.chatOpacity());
        add("chatLineSpacing", CHAT, options.chatLineSpacing());
        add("chatScale", CHAT, options.chatScale());
        add("chatWidth", CHAT, options.chatWidth());
        add("chatHeightFocused", CHAT, options.chatHeightFocused());
        add("chatHeightUnfocused", CHAT, options.chatHeightUnfocused());
        add("chatDelay", CHAT, options.chatDelay());
        add("chatColors", CHAT, options.chatColors());
        add("chatLinks", CHAT, options.chatLinks());
        add("chatLinksPrompt", CHAT, options.chatLinksPrompt());
        add("autoSuggestions", CHAT, options.autoSuggestions());
        add("textBackgroundOpacity", CHAT, options.textBackgroundOpacity());
        add("backgroundForChatOnly", CHAT, options.backgroundForChatOnly());
        add("hideMatchedNames", CHAT, options.hideMatchedNames());
        add("onlyShowSecureChat", CHAT, options.onlyShowSecureChat());
        add("saveChatDrafts", CHAT, options.saveChatDrafts());
        add("notificationDisplayTime", CHAT, options.notificationDisplayTime());
    }

    private void addAccessibility(Options options) {
        add("highContrast", ACCESSIBILITY, options.highContrast());
        add("highContrastBlockOutline", ACCESSIBILITY, options.highContrastBlockOutline());
        add("narrator", ACCESSIBILITY, options.narrator());
        add("narratorHotkey", ACCESSIBILITY, options.narratorHotkey());
        add("hideLightningFlashes", ACCESSIBILITY, options.hideLightningFlash());
        add("hideSplashTexts", ACCESSIBILITY, options.hideSplashTexts());
        add("darkMojangStudiosBackground", ACCESSIBILITY, options.darkMojangStudiosBackground());
        add("forceUnicodeFont", ACCESSIBILITY, options.forceUnicodeFont());
        add("japaneseGlyphVariants", ACCESSIBILITY, options.japaneseGlyphVariants());
        add("mainHand", ACCESSIBILITY, options.mainHand());
        add("showAutosaveIndicator", ACCESSIBILITY, options.showAutosaveIndicator());
        addEntry(new BooleanFieldOptionEntry(
                "advancedItemTooltips", ACCESSIBILITY, () -> options.advancedItemTooltips,
                value -> options.advancedItemTooltips = value));
    }

    private <T> void add(String key, String category, OptionInstance<T> option) {
        addEntry(new InstanceOptionEntry<>(key, category, option));
    }

    private void addEntry(OptionEntry entry) {
        entriesByKey.put(entry.key(), entry);
    }
}
