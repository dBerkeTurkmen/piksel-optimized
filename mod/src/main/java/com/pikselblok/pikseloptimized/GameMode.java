package com.pikselblok.pikseloptimized;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Game modes a server advertises in its name or MOTD; a server usually has several (a network lists all of them). */
public enum GameMode {
    SURVIVAL("Survival", List.of("survival", "smp", "hayatta kalma", "vanilla")),
    SKYBLOCK("Skyblock", List.of("skyblock", "sky block", "oneblock", "one block")),
    LIFESTEAL("Lifesteal", List.of("lifesteal", "life steal")),
    BOXPVP("Box", List.of("boxpvp", "box pvp", "box smp")),
    PVP("PvP", List.of("pvp", "practice", "kitpvp", "kit pvp", "duels", "crystal")),
    BEDWARS("BedWars", List.of("bedwars", "bed wars")),
    SKYWARS("SkyWars", List.of("skywars", "sky wars")),
    MINIGAMES("Minigames", List.of("minigame", "mini game", "murder", "build battle", "party games")),
    FACTIONS("Factions", List.of("faction", "fraksiyon")),
    PRISON("Prison", List.of("prison", "hapishane")),
    TOWNY("Towny", List.of("towny", "nations", "earth smp", "earthmc")),
    ANARCHY("Anarchy", List.of("anarchy", "anarşi", "anarsi")),
    CREATIVE("Creative", List.of("creative", "plot", "yaratıcı")),
    RPG("RPG", List.of("rpg", "mmo", "dungeon", "zindan")),
    PARKOUR("Parkour", List.of("parkour", "parkur"));

    public final String label;
    private final List<String> keywords;

    GameMode(String label, List<String> keywords) {
        this.label = label;
        this.keywords = keywords;
    }

    /** Text must already be folded with TextNormalizer. */
    public static Set<GameMode> detect(String foldedText) {
        Set<GameMode> modes = EnumSet.noneOf(GameMode.class);
        for (GameMode mode : values()) {
            for (String keyword : mode.keywords) {
                if (foldedText.contains(keyword)) {
                    modes.add(mode);
                    break;
                }
            }
        }
        // "Box PvP" and "Lifesteal SMP" name their own mode; the generic word inside is not a second one.
        if (modes.contains(GameMode.BOXPVP)) {
            modes.remove(GameMode.PVP);
        }
        return modes;
    }
}
