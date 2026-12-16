package com.pikselblok.pikselagent.packets;

import com.pikselblok.pikselagent.PacketDirection;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * Which packets a query or a recording session wants. Type filters are case-insensitive substrings matched against
 * the type id (e.g. {@code minecraft:system_chat}) and the class simple name; an empty include list accepts all.
 */
record PacketFilter(@Nullable PacketDirection direction, List<String> includeTypes, List<String> excludeTypes) {
    static final PacketFilter ALL = new PacketFilter(null, List.of(), List.of());

    PacketFilter {
        includeTypes = lowercase(includeTypes);
        excludeTypes = lowercase(excludeTypes);
    }

    boolean matches(PacketLogEntry entry) {
        if (direction != null && entry.direction() != direction) {
            return false;
        }
        if (!includeTypes.isEmpty() && !matchesAny(entry, includeTypes)) {
            return false;
        }
        return !matchesAny(entry, excludeTypes);
    }

    private static boolean matchesAny(PacketLogEntry entry, List<String> lowercaseFilters) {
        if (lowercaseFilters.isEmpty()) {
            return false;
        }
        String typeId = entry.typeId().toLowerCase(Locale.ROOT);
        String className = entry.className().toLowerCase(Locale.ROOT);
        for (String filter : lowercaseFilters) {
            if (typeId.contains(filter) || className.contains(filter)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> lowercase(List<String> filters) {
        return filters.stream()
                .map(filter -> filter.strip().toLowerCase(Locale.ROOT))
                .filter(filter -> !filter.isEmpty())
                .toList();
    }
}
