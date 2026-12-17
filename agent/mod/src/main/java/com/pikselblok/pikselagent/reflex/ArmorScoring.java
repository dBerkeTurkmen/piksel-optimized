package com.pikselblok.pikselagent.reflex;

import org.jspecify.annotations.Nullable;

/** Decides whether an armor piece in the inventory beats the one worn in the same slot. No Minecraft types. */
final class ArmorScoring {
    // Below this share of its durability left a piece is about to break and counts for half.
    private static final double WORN_OUT_FRACTION = 0.1;
    private static final double TOUGHNESS_WEIGHT = 0.5;
    private static final double KNOCKBACK_RESISTANCE_WEIGHT = 5.0;
    // Enchantments (protection, thorns, unbreaking) are not read individually; any enchantment breaks ties upward.
    private static final double ENCHANTED_BONUS = 1.0;
    private static final double MINIMUM_GAIN = 0.01;

    private ArmorScoring() {}

    /** Armor points, toughness, knockback resistance and wear of one piece. */
    record ArmorStats(double defense, double toughness, double knockbackResistance, double durabilityFraction, boolean enchanted) {}

    static double score(ArmorStats stats) {
        double base = stats.defense()
                + stats.toughness() * TOUGHNESS_WEIGHT
                + stats.knockbackResistance() * KNOCKBACK_RESISTANCE_WEIGHT
                + (stats.enchanted() ? ENCHANTED_BONUS : 0.0);
        return stats.durabilityFraction() < WORN_OUT_FRACTION ? base / 2 : base;
    }

    /** A candidate with no armor points (elytra, carved pumpkin) is never an upgrade; an empty slot takes any piece. */
    static boolean isUpgrade(ArmorStats candidate, @Nullable ArmorStats worn) {
        if (candidate.defense() <= 0) {
            return false;
        }
        return worn == null || score(candidate) > score(worn) + MINIMUM_GAIN;
    }
}
