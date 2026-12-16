package com.pikselblok.pikseloptimized;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Flags servers that are probably scams. On 2026-12-13 a list site gave us donutsmp-og.com: a copied big-server name,
 * max players 100000 with a five-digit online count, and a "verify" MOTD leading to a Microsoft sign-in code phishing
 * screen. Catalog servers are never flagged: their names and numbers were checked by hand.
 */
public final class ServerTrust {
    private static final List<String> PHISHING_WORDS = List.of(
            "verify", "verification", "doğrula", "dogrula", "security code", "enter code", "enter the code",
            "microsoft code", "authenticate", "link your account");
    private static final int INFLATED_MAX_PLAYERS = 100_000;
    private static final int INFLATED_ONLINE = 10_000;

    private ServerTrust() {}

    /** Why the server looks like a scam, in player-facing English, or null when nothing is wrong. */
    public static @Nullable String warning(
            ServerCatalog catalog, String host, String foldedListName, String foldedMotd, int online, int max) {
        if (catalog.entry(host) != null) {
            return null;
        }
        for (String word : PHISHING_WORDS) {
            if (foldedMotd.contains(word)) {
                return "Possible account theft: the MOTD asks you to verify";
            }
        }
        String brand = catalog.impersonatedBrand(host, foldedListName);
        if (brand != null) {
            return "Possible impostor: uses the name " + brand + " but is not its official address";
        }
        if (max >= INFLATED_MAX_PLAYERS && online >= INFLATED_ONLINE) {
            return "Player count looks inflated";
        }
        if (online >= 0 && !PlayerCountFormat.isPlausible(online, max)) {
            return "Player count is fake";
        }
        return null;
    }
}
