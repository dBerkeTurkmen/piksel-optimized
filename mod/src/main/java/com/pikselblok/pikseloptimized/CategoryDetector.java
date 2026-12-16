package com.pikselblok.pikseloptimized;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Guesses a server's region: a "[DE]" list-name prefix, then the address ending, then the MOTD language. The user can
 * override it per server.
 */
public final class CategoryDetector {
    // Each one alone marks a Turkish server: words no other server language uses.
    private static final List<String> STRONG_TURKISH_WORDS = List.of(
            "sunucu", "hoş geldin", "hos geldin", "hoşgeldin", "hosgeldin", "türk", "turkiye", "oyna", "ödül",
            "etkinlik", "yakında", "yakinda", "açıldı", "acildi", "ücretsiz");
    // Shared with Polish ("sezon"), Indonesian ("aktif") or others: two of them are needed.
    private static final List<String> WEAK_TURKISH_WORDS =
            List.of("sezon", "aktif", "yeni", "açık", "acik", "sürüm", "surum", "oyuncu", "hemen", "şimdi", "simdi");
    // Turkish case suffixes after a number or time: "20:00'da", "1.21'de", "2.sezon'dan".
    private static final Pattern TURKISH_SUFFIX = Pattern.compile("['’](da|de|ta|te|dan|den|tan|ten|ya|ye)\\b");
    private static final String TURKISH_ONLY_LETTERS = "ğĞşŞıİ";
    private static final Pattern REGION_PREFIX = Pattern.compile("\\[([A-Z]{2})\\]\\s*");

    private CategoryDetector() {}

    public static ServerCategory detect(String listName, String address, String motd) {
        String host = hostOf(address);
        if (host.equals("localhost")
                || host.startsWith("127.")
                || host.startsWith("192.168.")
                || host.startsWith("10.")
                || host.endsWith(".local")) {
            return ServerCategory.LOCAL;
        }
        ServerCategory prefixed = listNamePrefix(listName);
        if (prefixed != null) {
            return prefixed;
        }
        ServerCategory byDomain = ServerCategory.byHost(host);
        if (byDomain != null) {
            return byDomain;
        }
        if (host.startsWith("oyna.") || looksTurkish(motd)) {
            return ServerCategory.TURKEY;
        }
        ServerCategory byLanguage = RegionLanguage.guess(motd);
        return byLanguage != null ? byLanguage : ServerCategory.GLOBAL;
    }

    /** The region of a list name written as "[DE] Gomme", or null without such a prefix. */
    static @Nullable ServerCategory listNamePrefix(String listName) {
        Matcher matcher = REGION_PREFIX.matcher(listName);
        return matcher.lookingAt() ? ServerCategory.byCode(matcher.group(1)) : null;
    }

    /** The list name without its region prefix: the row shows the region as a tag instead. */
    static String withoutRegionPrefix(String listName) {
        Matcher matcher = REGION_PREFIX.matcher(listName);
        return matcher.lookingAt() && ServerCategory.byCode(matcher.group(1)) != null
                ? listName.substring(matcher.end())
                : listName;
    }

    static boolean looksTurkish(String text) {
        for (int index = 0; index < text.length(); index++) {
            if (TURKISH_ONLY_LETTERS.indexOf(text.charAt(index)) >= 0) {
                return true;
            }
        }
        String folded = TextNormalizer.fold(text);
        if (TURKISH_SUFFIX.matcher(folded).find()) {
            return true;
        }
        int weakHits = 0;
        for (String word : STRONG_TURKISH_WORDS) {
            if (folded.contains(word)) {
                return true;
            }
        }
        for (String word : WEAK_TURKISH_WORDS) {
            if (folded.contains(word)) {
                weakHits++;
            }
        }
        return weakHits >= 2;
    }

    public static String hostOf(String address) {
        String lower = address.trim().toLowerCase(Locale.ROOT);
        int colon = lower.lastIndexOf(':');
        return colon > 0 ? lower.substring(0, colon) : lower;
    }
}
