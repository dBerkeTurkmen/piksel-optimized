package com.pikselblok.pikselagent.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PlayerCountParserTest {
    private static PlayerCountParser.ParsedCount single(String text) {
        List<PlayerCountParser.ParsedCount> counts = PlayerCountParser.parse(text);
        assertEquals(1, counts.size(), "counts in: " + text + " -> " + counts);
        return counts.get(0);
    }

    @Test
    void englishOnlineLabelWithColourCodes() {
        PlayerCountParser.ParsedCount count = single("\u00a7a\u00a7lOnline: \u00a7f123");
        assertEquals(123, count.online());
        assertNull(count.maximum());
        assertTrue(count.labelled());
    }

    @Test
    void turkishLabelWithRatio() {
        PlayerCountParser.ParsedCount count = single("\u00a76Oyuncular \u00bb \u00a7e45/100");
        assertEquals(45, count.online());
        assertEquals(100, count.maximum());
    }

    @Test
    void turkishThousandsSeparator() {
        assertEquals(1234, single("\u00c7evrimi\u00e7i Oyuncu \u00bb 1.234").online());
    }

    @Test
    void uppercaseDottedTurkishI() {
        assertEquals(17, single("\u00c7EVR\u0130M\u0130\u00c7\u0130: 17").online());
    }

    @Test
    void numberBeforeKeyword() {
        assertEquals(88, single("88 oyuncu \u00e7evrimi\u00e7i").online());
        assertEquals(12, single("12 players online").online());
    }

    @Test
    void playersOnlineLabelPicksTheNumber() {
        PlayerCountParser.ParsedCount count = single("Players online: 5/20");
        assertEquals(5, count.online());
        assertEquals(20, count.maximum());
    }

    @Test
    void bareRatioIsFlaggedUnlabelled() {
        PlayerCountParser.ParsedCount count = single("\u00a77 3/10");
        assertEquals(3, count.online());
        assertEquals(10, count.maximum());
        assertEquals(false, count.labelled());
    }

    @Test
    void ignoresDatesPingsAndAddresses() {
        assertTrue(PlayerCountParser.parse("12/05/2026").isEmpty());
        assertTrue(PlayerCountParser.parse("Ping: 45ms").isEmpty());
        assertTrue(PlayerCountParser.parse("play.example.com").isEmpty());
        assertTrue(PlayerCountParser.parse("Coins: 1,500").isEmpty());
    }

    @Test
    void ignoresRatioWhereMaximumIsBelowOnline() {
        assertTrue(PlayerCountParser.parse("Online 24/7").isEmpty());
    }
}
