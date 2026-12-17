package com.pikselblok.pikselagent.construction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Items a build needs against what the inventory holds. */
final class MaterialTally {
    record Line(String itemId, int needed, int inInventory, int missing) {}

    private MaterialTally() {}

    /** Lines sorted by most missing first, then item id. With infinite materials (creative) nothing is missing. */
    static List<Line> tally(Map<String, Integer> needed, Map<String, Integer> inInventory, boolean infiniteMaterials) {
        List<Line> lines = new ArrayList<>(needed.size());
        for (Map.Entry<String, Integer> entry : needed.entrySet()) {
            int have = inInventory.getOrDefault(entry.getKey(), 0);
            int missing = infiniteMaterials ? 0 : Math.max(0, entry.getValue() - have);
            lines.add(new Line(entry.getKey(), entry.getValue(), have, missing));
        }
        lines.sort(Comparator.comparingInt(Line::missing).reversed().thenComparing(Line::itemId));
        return lines;
    }

    static List<Line> missingOnly(List<Line> lines) {
        return lines.stream().filter(line -> line.missing() > 0).toList();
    }
}
