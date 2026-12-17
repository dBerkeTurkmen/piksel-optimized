package com.pikselblok.pikselagent.reflex;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pikselblok.pikselagent.reflex.ArmorScoring.ArmorStats;
import org.junit.jupiter.api.Test;

class ArmorScoringTest {
    private static final ArmorStats IRON_CHESTPLATE = new ArmorStats(6, 0, 0, 1.0, false);
    private static final ArmorStats DIAMOND_CHESTPLATE = new ArmorStats(8, 2, 0, 1.0, false);
    private static final ArmorStats NETHERITE_CHESTPLATE = new ArmorStats(8, 3, 0.1, 1.0, false);
    private static final ArmorStats ELYTRA = new ArmorStats(0, 0, 0, 1.0, false);

    @Test
    void emptySlotTakesAnyPieceWithArmorPoints() {
        assertTrue(ArmorScoring.isUpgrade(IRON_CHESTPLATE, null));
    }

    @Test
    void emptySlotIgnoresPiecesWithoutArmorPoints() {
        assertFalse(ArmorScoring.isUpgrade(ELYTRA, null));
    }

    @Test
    void tierOrderIsIronDiamondNetherite() {
        assertTrue(ArmorScoring.isUpgrade(DIAMOND_CHESTPLATE, IRON_CHESTPLATE));
        assertTrue(ArmorScoring.isUpgrade(NETHERITE_CHESTPLATE, DIAMOND_CHESTPLATE));
        assertFalse(ArmorScoring.isUpgrade(IRON_CHESTPLATE, DIAMOND_CHESTPLATE));
    }

    @Test
    void identicalPieceIsNotAnUpgrade() {
        assertFalse(ArmorScoring.isUpgrade(DIAMOND_CHESTPLATE, DIAMOND_CHESTPLATE));
    }

    @Test
    void enchantedBeatsPlainOfTheSameTier() {
        ArmorStats enchanted = new ArmorStats(8, 2, 0, 1.0, true);
        assertTrue(ArmorScoring.isUpgrade(enchanted, DIAMOND_CHESTPLATE));
        assertFalse(ArmorScoring.isUpgrade(DIAMOND_CHESTPLATE, enchanted));
    }

    @Test
    void nearlyBrokenWornPieceIsReplacedByAWeakerFreshOne() {
        ArmorStats wornOutDiamond = new ArmorStats(8, 2, 0, 0.05, false);
        assertTrue(ArmorScoring.isUpgrade(IRON_CHESTPLATE, wornOutDiamond));
    }

    @Test
    void nearlyBrokenCandidateDoesNotReplaceAGoodPiece() {
        ArmorStats wornOutDiamond = new ArmorStats(8, 2, 0, 0.05, false);
        assertFalse(ArmorScoring.isUpgrade(wornOutDiamond, IRON_CHESTPLATE));
    }
}
