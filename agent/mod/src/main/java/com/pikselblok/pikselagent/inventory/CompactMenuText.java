package com.pikselblok.pikselagent.inventory;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * One line per meaningful slot of a server GUI, for planners that read menus every turn: a chest-GUI read is ~12 KB of
 * JSON, most of it decorative glass panes, which pushes the model to screenshots and wrong clicks.
 */
final class CompactMenuText {
    private static final int MAX_LINE_LENGTH = 240;

    private CompactMenuText() {}

    record Result(JsonArray lines, int fillerHidden) {}

    static Result of(JsonArray slots) {
        JsonArray lines = new JsonArray();
        int fillerHidden = 0;
        for (JsonElement element : slots) {
            JsonObject slot = element.getAsJsonObject();
            JsonElement itemElement = slot.get("item");
            if (itemElement == null || !itemElement.isJsonObject()) {
                continue;
            }
            JsonObject item = itemElement.getAsJsonObject();
            List<String> lore = loreLines(item);
            if (isFiller(item, lore)) {
                fillerHidden++;
                continue;
            }
            lines.add(describe(slot.get("menuSlot").getAsInt(), item, lore));
        }
        return new Result(lines, fillerHidden);
    }

    // Decoration panes have a blank or default name and no lore; named panes ("+1", "Sonraki sayfa") are buttons.
    private static boolean isFiller(JsonObject item, List<String> lore) {
        String id = item.get("id").getAsString();
        if (!id.endsWith("glass_pane")) {
            return false;
        }
        boolean defaultName = !item.has("hasCustomName") || !item.get("hasCustomName").getAsBoolean();
        return lore.isEmpty() && (defaultName || itemName(item).isBlank());
    }

    private static String describe(int menuSlot, JsonObject item, List<String> lore) {
        StringBuilder line = new StringBuilder();
        line.append(menuSlot).append(": ").append(item.get("id").getAsString().replace("minecraft:", ""));
        int count = item.has("count") ? item.get("count").getAsInt() : 1;
        if (count != 1) {
            line.append(" x").append(count);
        }
        line.append(" \"").append(itemName(item).strip()).append('"');
        List<String> shownLore = new ArrayList<>();
        for (String loreLine : lore) {
            if (!loreLine.isBlank()) {
                shownLore.add(loreLine.strip());
            }
        }
        if (!shownLore.isEmpty()) {
            line.append(" | ").append(String.join(" | ", shownLore));
        }
        return line.length() > MAX_LINE_LENGTH ? line.substring(0, MAX_LINE_LENGTH) + "…" : line.toString();
    }

    private static String itemName(JsonObject item) {
        return item.has("name") ? item.get("name").getAsString() : "";
    }

    private static List<String> loreLines(JsonObject item) {
        List<String> lore = new ArrayList<>();
        JsonElement loreElement = item.get("lore");
        if (loreElement != null && loreElement.isJsonArray()) {
            for (JsonElement line : loreElement.getAsJsonArray()) {
                lore.add(line.getAsString());
            }
        }
        return lore;
    }
}
