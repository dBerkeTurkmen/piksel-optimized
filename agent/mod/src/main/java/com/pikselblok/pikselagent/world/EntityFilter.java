package com.pikselblok.pikselagent.world;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** The {@code types} parameter of {@code /world/entities}: comma-separated groups and entity type ids. */
final class EntityFilter {
    record EntityFacts(String typeId, boolean isPlayer, boolean isHostile, boolean isItem) {}

    private final boolean matchesAnything;
    private final boolean wantsPlayers;
    private final boolean wantsHostile;
    private final boolean wantsItems;
    private final Set<String> typeIds;

    private EntityFilter(boolean wantsPlayers, boolean wantsHostile, boolean wantsItems, Set<String> typeIds) {
        this.matchesAnything = !wantsPlayers && !wantsHostile && !wantsItems && typeIds.isEmpty();
        this.wantsPlayers = wantsPlayers;
        this.wantsHostile = wantsHostile;
        this.wantsItems = wantsItems;
        this.typeIds = typeIds;
    }

    /** A blank specification matches every entity. Ids without a namespace mean {@code minecraft:}. */
    static EntityFilter parse(String specification) {
        boolean wantsPlayers = false;
        boolean wantsHostile = false;
        boolean wantsItems = false;
        Set<String> typeIds = new HashSet<>();
        for (String rawToken : specification.split(",")) {
            String token = rawToken.strip().toLowerCase(Locale.ROOT);
            switch (token) {
                case "" -> {}
                case "players" -> wantsPlayers = true;
                case "hostile" -> wantsHostile = true;
                case "items" -> wantsItems = true;
                default -> typeIds.add(token.contains(":") ? token : "minecraft:" + token);
            }
        }
        return new EntityFilter(wantsPlayers, wantsHostile, wantsItems, typeIds);
    }

    boolean matches(EntityFacts facts) {
        return matchesAnything
                || (wantsPlayers && facts.isPlayer())
                || (wantsHostile && facts.isHostile())
                || (wantsItems && facts.isItem())
                || typeIds.contains(facts.typeId());
    }
}
