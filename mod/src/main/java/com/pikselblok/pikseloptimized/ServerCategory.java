package com.pikselblok.pikseloptimized;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The region a server plays in, by language more than by border. code is the list-name prefix ("[DE] Gomme") and the
 * row tag; topLevelDomains are the address endings that mark the region on their own.
 */
public enum ServerCategory {
    TURKEY("Turkey", "TR", List.of("tr")),
    GERMANY("Germany", "DE", List.of("de", "at", "ch")),
    FRANCE("France", "FR", List.of("fr", "be")),
    POLAND("Poland", "PL", List.of("pl")),
    CZECHIA("Czechia & Slovakia", "CZ", List.of("cz", "sk")),
    RUSSIA("Russia & CIS", "RU", List.of("ru", "su", "ua", "by", "kz")),
    SPAIN("Spain & Latin America", "ES", List.of("es", "mx", "ar", "cl", "pe")),
    BRAZIL("Brazil & Portugal", "BR", List.of("br", "pt")),
    ITALY("Italy", "IT", List.of("it")),
    NETHERLANDS("Netherlands", "NL", List.of("nl")),
    GLOBAL("Global", "", List.of()),
    LOCAL("Local", "", List.of());

    public final String label;
    public final String code;
    public final List<String> topLevelDomains;

    ServerCategory(String label, String code, List<String> topLevelDomains) {
        this.label = label;
        this.code = code;
        this.topLevelDomains = topLevelDomains;
    }

    /** Every region except Local, in menu order. */
    static List<ServerCategory> regions() {
        return List.of(values()).subList(0, LOCAL.ordinal());
    }

    static @Nullable ServerCategory byCode(String code) {
        for (ServerCategory category : values()) {
            if (!category.code.isEmpty() && category.code.equals(code)) {
                return category;
            }
        }
        return null;
    }

    static @Nullable ServerCategory byHost(String host) {
        int dot = host.lastIndexOf('.');
        String ending = dot < 0 ? "" : host.substring(dot + 1);
        for (ServerCategory category : values()) {
            if (category.topLevelDomains.contains(ending)) {
                return category;
            }
        }
        return null;
    }
}
