package com.pikselblok.pikseloptimized;

import java.util.EnumSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * What the browser derives from one server's name, address and last status answer. Computed once per change of those
 * inputs (ServerBrowser caches it), since filtering and sorting read it for every server every second.
 */
public record ServerFacts(
        String host,
        ServerCategory detectedCategory,
        Set<GameMode> modes,
        @Nullable VersionRange versions,
        @Nullable String warning,
        String foldedSearchText) {

    public static ServerFacts derive(
            ServerCatalog catalog, String listName, String address, String motd, String versionText, int online, int max) {
        String host = CategoryDetector.hostOf(address);
        String foldedName = TextNormalizer.fold(listName);
        String foldedMotd = TextNormalizer.fold(motd);
        ServerCatalog.Entry entry = catalog.entry(host);
        ServerCategory category = entry != null && entry.category() != null
                ? entry.category()
                : CategoryDetector.detect(listName, address, motd);
        Set<GameMode> modes = entry != null && entry.modes() != null && !entry.modes().isEmpty()
                ? EnumSet.copyOf(entry.modes())
                : GameMode.detect(foldedName + " " + foldedMotd);
        return new ServerFacts(
                host,
                category,
                modes,
                VersionRange.parse(versionText),
                ServerTrust.warning(catalog, host, foldedName, foldedMotd, online, max),
                foldedName + " " + host + " " + foldedMotd);
    }

    /** Space-separated words that must all appear in the name, address or MOTD; fancy letters count as plain. */
    public boolean matchesSearch(String query) {
        for (String word : TextNormalizer.fold(query).trim().split("\\s+")) {
            if (!word.isEmpty() && !foldedSearchText.contains(word)) {
                return false;
            }
        }
        return true;
    }
}
