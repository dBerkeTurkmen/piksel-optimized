package com.pikselblok.pikseloptimized;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class ServerFactsTest {
    private static final ServerCatalog CATALOG = ServerCatalog.parse("""
            {"brands": {"donutsmp": ["donutsmp.net"]},
             "servers": {"donutsmp.net": {"category": "GLOBAL", "modes": ["SURVIVAL"]}}}""");

    @Test
    void decorativeLettersFoldToPlainText() {
        assertEquals("tony 2. sezon 20:00'da aktif", TextNormalizer.fold("ᴛᴏɴʏ 2. ѕᴇᴢᴏɴ 20:00'ᴅᴀ ᴀᴋᴛɪꜰ"));
        assertEquals("skyblock", TextNormalizer.fold("ＳＫＹＢＬＯＣＫ"));
        assertEquals("minigames türkiye", TextNormalizer.fold("MINIGAMES TÜRKİYE"));
    }

    @Test
    void smallCapsTurkishMotdIsTurkey() {
        assertEquals(ServerCategory.TURKEY,
                CategoryDetector.detect("Craftlitus", "play.craftlitus.com", "ᴛᴏɴʏ 2. ѕᴇᴢᴏɴ 20:00'ᴅᴀ ᴀᴋᴛɪꜰ"));
    }

    @Test
    void oneSharedWordIsNotEnoughForTurkey() {
        assertEquals(ServerCategory.POLAND, CategoryDetector.detect("Gildia", "mc.gildia.net", "Nowy sezon juz jest!"));
        assertEquals(ServerCategory.GLOBAL, CategoryDetector.detect("Hypixel", "mc.hypixel.net", "Hypixel Network [1.8-1.21]"));
    }

    @Test
    void regionFromListNamePrefixThenDomainThenLanguage() {
        assertEquals(ServerCategory.GERMANY, CategoryDetector.detect("[DE] Gomme", "gommehd.net", "Minigames"));
        assertEquals("Gomme", CategoryDetector.withoutRegionPrefix("[DE] Gomme"));
        assertEquals("[XX] Odd", CategoryDetector.withoutRegionPrefix("[XX] Odd"));
        assertEquals(ServerCategory.CZECHIA, CategoryDetector.detect("Craft", "mc.craft.cz", "Survival"));
        assertEquals(ServerCategory.BRAZIL, CategoryDetector.detect("Rede", "jogar.rede.com.br", "Survival"));
        assertEquals(ServerCategory.TURKEY, CategoryDetector.detect("Turk", "mc.turk.com.tr", "Survival"));
    }

    @Test
    void regionFromMotdLanguage() {
        assertEquals(ServerCategory.GERMANY, detectMotd("GrieferGames - Größter Citybuild-Server"));
        assertEquals(ServerCategory.GERMANY, detectMotd("Willkommen auf unserem Netzwerk"));
        assertEquals(ServerCategory.FRANCE, detectMotd("Bienvenue sur le serveur, rejoins-nous !"));
        assertEquals(ServerCategory.POLAND, detectMotd("Zapraszamy na serwer! Nowa edycja"));
        assertEquals(ServerCategory.CZECHIA, detectMotd("Nejlepší český server pro hráče"));
        assertEquals(ServerCategory.RUSSIA, detectMotd("Выживание • SkyBlock • Анархия"));
        assertEquals(ServerCategory.SPAIN, detectMotd("¡Únete a la nueva temporada!"));
        assertEquals(ServerCategory.BRAZIL, detectMotd("Venha jogar com os melhores jogadores do Brasil"));
        assertEquals(ServerCategory.ITALY, detectMotd("Benvenuto! Nuova stagione aperta"));
        assertEquals(ServerCategory.NETHERLANDS, detectMotd("Welkom bij de gezelligste server van Nederland"));
        assertEquals(ServerCategory.TURKEY, detectMotd("ᴛᴏɴʏ 2. ѕᴇᴢᴏɴ 20:00'ᴅᴀ ᴀᴋᴛɪꜰ"));
        // Decorative Cyrillic look-alikes spell Latin words; they must not make a server Russian.
        assertEquals(ServerCategory.GLOBAL, detectMotd("ѕᴋʏʙʟᴏᴄᴋ ѕᴇᴀѕᴏɴ 5 | Join now"));
        assertEquals(ServerCategory.GLOBAL, detectMotd("Die and respawn in the best PvP server"));
    }

    private static ServerCategory detectMotd(String motd) {
        return CategoryDetector.detect("Server", "play.example.net", motd);
    }

    @Test
    void gameModesComeFromNameAndMotd() {
        assertEquals(EnumSet.of(GameMode.SKYBLOCK, GameMode.LIFESTEAL),
                GameMode.detect(TextNormalizer.fold("ꜱᴋʏʙʟᴏᴄᴋ | Lifesteal")));
        assertEquals(EnumSet.of(GameMode.BOXPVP), GameMode.detect("box pvp season 4"));
    }

    @Test
    void versionRangeFromProxyText() {
        VersionRange range = VersionRange.parse("Velocity 1.7.2-26.4");
        assertNotNull(range);
        assertEquals("1.7.2–26.4", range.toString());
        VersionRange wildcard = VersionRange.parse("BungeeCord 1.8.x-26.x");
        assertNotNull(wildcard);
        assertEquals(new MinecraftVersion(1, 8, 0), wildcard.lowest());
        assertNull(VersionRange.parse("§cMaintenance"));
    }

    @Test
    void joinableDependsOnViaFabricPlus() {
        MinecraftVersion client = new MinecraftVersion(1, 21, 11);
        VersionRange newOnly = new VersionRange(new MinecraftVersion(26, 3, 0), new MinecraftVersion(26, 4, 0));
        assertFalse(newOnly.acceptsClient(client, new MinecraftVersion(26, 2, 0)));
        assertTrue(newOnly.acceptsClient(client, new MinecraftVersion(26, 4, 0)));
        VersionRange oldLine = VersionRange.parse("1.8-1.21");
        assertNotNull(oldLine);
        assertTrue(oldLine.acceptsClient(client, null));
        VersionRange single = VersionRange.parse("Paper 1.20.4");
        assertNotNull(single);
        assertFalse(single.acceptsClient(client, null));
    }

    @Test
    void phishingImpersonationAndInflatedCountsAreFlagged() {
        assertNotNull(ServerTrust.warning(CATALOG, "play.example.net", "example", "verify to join", 10, 100));
        assertNotNull(ServerTrust.warning(CATALOG, "donutsmp-og.com", "donut og", "", 10, 100));
        assertNotNull(ServerTrust.warning(CATALOG, "x.net", "donutsmp", "", 10, 100));
        assertNotNull(ServerTrust.warning(CATALOG, "huge.net", "huge", "", 45_000, 100_000));
        assertNull(ServerTrust.warning(CATALOG, "eu.donutsmp.net", "donutsmp", "", 25_000, 100_000));
        assertNull(ServerTrust.warning(CATALOG, "small.net", "small", "survival", 40, 100));
    }

    @Test
    void searchMatchesEveryWordInFoldedText() {
        ServerFacts facts = ServerFacts.derive(CATALOG, "Zenit", "play.zenitmc.com", "ꜱᴜʀᴠɪᴠᴀʟ yeni sezon", "1.16-26.2", 5, 100);
        assertTrue(facts.matchesSearch("zenit survival"));
        assertTrue(facts.matchesSearch("ZENITMC"));
        assertFalse(facts.matchesSearch("skyblock"));
    }

    @Test
    void catalogBeatsGuessesForKnownHosts() {
        ServerFacts facts = ServerFacts.derive(CATALOG, "Donut", "eu.donutsmp.net", "Türkçe bir şey", "", 5, 100);
        assertEquals(ServerCategory.GLOBAL, facts.detectedCategory());
        assertEquals(EnumSet.of(GameMode.SURVIVAL), facts.modes());
    }

    @Test
    void trendComparesWithAboutAnHourAgo() {
        long now = 1_000 * PlayerHistory.BUCKET_MILLIS;
        NavigableMap<Long, Integer> samples = new TreeMap<>(Map.of(996L, 40, 1_000L, 55));
        assertEquals(15, PlayerHistory.trend(samples, now));
        assertNull(PlayerHistory.trend(new TreeMap<>(Map.of(999L, 40, 1_000L, 55)), now));
    }

    @Test
    void mergeKeepsBothInstancesBucketsAndDropsOldOnes() {
        long now = 1_000 * PlayerHistory.BUCKET_MILLIS;
        Map<String, TreeMap<Long, Integer>> merged = PlayerHistory.merge(
                Map.of("a", new TreeMap<>(Map.of(1L, 9, 999L, 10))),
                Map.of("a", new TreeMap<>(Map.of(999L, 11, 1_000L, 12))),
                now);
        assertEquals(new TreeMap<>(Map.of(999L, 11, 1_000L, 12)), merged.get("a"));
    }

    @Test
    void iconFileNamesAreSafe() {
        assertEquals("play.example.net_25566.png", ServerIconCache.fileName("play.example.net:25566"));
    }
}
