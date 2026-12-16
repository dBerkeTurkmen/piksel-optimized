package com.pikselblok.pikseloptimized;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CategoryDetectorTest {
    @Test
    void localAddressesAreLocal() {
        assertEquals(ServerCategory.LOCAL, CategoryDetector.detect("Dev", "localhost:25565", ""));
        assertEquals(ServerCategory.LOCAL, CategoryDetector.detect("LAN", "192.168.1.20", ""));
    }

    @Test
    void turkishDomainNamePrefixOrMotdIsTurkey() {
        assertEquals(ServerCategory.TURKEY, CategoryDetector.detect("Eldoria", "play.eldoria.com.tr", ""));
        assertEquals(ServerCategory.TURKEY, CategoryDetector.detect("Chicken", "oyna.chickennw.com", ""));
        assertEquals(ServerCategory.TURKEY, CategoryDetector.detect("[TR] MC4FUN", "play.mc4fun.net", ""));
        assertEquals(ServerCategory.TURKEY, CategoryDetector.detect("Zenit", "play.zenitmc.com", "Yeni sezon başladı"));
        assertEquals(ServerCategory.TURKEY, CategoryDetector.detect("X", "x.net", "EN İYİ SUNUCU"));
    }

    @Test
    void everythingElseIsGlobal() {
        assertEquals(ServerCategory.GLOBAL, CategoryDetector.detect("Hypixel", "mc.hypixel.net", "Hypixel Network [1.8-1.21]"));
    }

    @Test
    void compactPlayerCounts() {
        assertEquals("999", PlayerCountFormat.compact(999));
        assertEquals("3.4K", PlayerCountFormat.compact(3428));
        assertEquals("22K", PlayerCountFormat.compact(22249));
    }

    @Test
    void fakePlayerCountsAreNotPlausible() {
        assertTrue(PlayerCountFormat.isPlausible(28125, 200000));
        assertTrue(PlayerCountFormat.isPlausible(5, 0));
        assertFalse(PlayerCountFormat.isPlausible(67676767, 100));
        assertTrue(PlayerCountFormat.isPlausible(120, 100));
        assertFalse(PlayerCountFormat.isPlausible(201, 100));
        assertFalse(PlayerCountFormat.isPlausible(900000, 1000000));
    }
}
