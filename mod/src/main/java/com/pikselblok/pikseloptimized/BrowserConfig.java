package com.pikselblok.pikseloptimized;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/** Persisted in config/piksel-optimized.json; servers.dat stays vanilla so the mod can be removed at any time. */
public final class BrowserConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("piksel-optimized.json");
    // Written by the standalone server-browser mod before it was merged into Piksel Optimized (2026-12-16).
    private static final Path FILE_BEFORE_MERGE = FabricLoader.getInstance().getConfigDir().resolve("server-browser.json");
    private static final int RECENT_LIMIT = 12;

    public BrowserTab tab = BrowserTab.ALL;
    /** What the Region tab shows. */
    public ServerCategory region = ServerCategory.TURKEY;
    public SortMode sort = SortMode.PLAYERS;
    public boolean hideOffline = false;
    public boolean hideFull = false;
    public boolean onlyJoinable = false;
    public boolean showSuspicious = false;
    public boolean compactRows = false;
    public @Nullable GameMode modeFilter;
    /** Keyed by lowercased server address. */
    public Map<String, ServerCategory> categoryOverrides = new HashMap<>();

    public Set<String> favorites = new HashSet<>();
    /** Server keys, most recently joined first. */
    public List<String> recentlyPlayed = new ArrayList<>();

    public static BrowserConfig load() {
        Path source = Files.exists(FILE) ? FILE : FILE_BEFORE_MERGE;
        if (!Files.exists(source)) {
            return new BrowserConfig();
        }
        try {
            BrowserConfig config = GSON.fromJson(Files.readString(source, StandardCharsets.UTF_8), BrowserConfig.class);
            return config == null ? new BrowserConfig() : config.withDefaultsForMissingFields();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    // Gson leaves fields absent from an older file null, and an enum it does not know (a removed tab) null too.
    private BrowserConfig withDefaultsForMissingFields() {
        if (tab == null) {
            tab = BrowserTab.ALL;
        }
        if (region == null || region == ServerCategory.LOCAL) {
            region = ServerCategory.TURKEY;
        }
        if (sort == null) {
            sort = SortMode.PLAYERS;
        }
        if (categoryOverrides == null) {
            categoryOverrides = new HashMap<>();
        }
        categoryOverrides.values().removeIf(category -> category == null);
        if (favorites == null) {
            favorites = new HashSet<>();
        }
        if (recentlyPlayed == null) {
            recentlyPlayed = new ArrayList<>();
        }
        return this;
    }

    public void rememberPlayed(String key) {
        recentlyPlayed.remove(key);
        recentlyPlayed.addFirst(key);
        while (recentlyPlayed.size() > RECENT_LIMIT) {
            recentlyPlayed.removeLast();
        }
        save();
    }

    public void save() {
        try {
            Files.writeString(FILE, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
