package com.pikselblok.pikselagent.construction;

import java.util.Collections;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * A block state as text, e.g. {@code minecraft:oak_stairs[facing=east,half=bottom]}: the block id (namespace added
 * when missing) and its properties sorted by name, so two equal states always format the same.
 */
record BlockStateText(String blockId, SortedMap<String, String> properties) {
    BlockStateText {
        properties = Collections.unmodifiableSortedMap(new TreeMap<>(properties));
    }

    static BlockStateText parse(String text) {
        String trimmed = text.trim();
        int open = trimmed.indexOf('[');
        String id = open < 0 ? trimmed : trimmed.substring(0, open).trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("block state without a block id: \"" + text + "\"");
        }
        TreeMap<String, String> properties = new TreeMap<>();
        if (open >= 0) {
            if (!trimmed.endsWith("]")) {
                throw new IllegalArgumentException("block state is missing the closing ]: \"" + text + "\"");
            }
            String inside = trimmed.substring(open + 1, trimmed.length() - 1).trim();
            if (!inside.isEmpty()) {
                for (String pair : inside.split(",")) {
                    int equals = pair.indexOf('=');
                    if (equals <= 0 || equals == pair.length() - 1) {
                        throw new IllegalArgumentException("bad property \"" + pair + "\" in \"" + text + "\"");
                    }
                    properties.put(pair.substring(0, equals).trim(), pair.substring(equals + 1).trim());
                }
            }
        }
        return new BlockStateText(withNamespace(id), properties);
    }

    static String withNamespace(String id) {
        return id.contains(":") ? id : "minecraft:" + id;
    }

    String format() {
        if (properties.isEmpty()) {
            return blockId;
        }
        StringBuilder text = new StringBuilder(blockId).append('[');
        boolean first = true;
        for (Map.Entry<String, String> property : properties.entrySet()) {
            if (!first) {
                text.append(',');
            }
            first = false;
            text.append(property.getKey()).append('=').append(property.getValue());
        }
        return text.append(']').toString();
    }

    boolean isAir() {
        return blockId.equals("minecraft:air") || blockId.equals("minecraft:cave_air")
                || blockId.equals("minecraft:void_air");
    }

    BlockStateText withProperty(String name, String value) {
        TreeMap<String, String> changed = new TreeMap<>(properties);
        changed.put(name, value);
        return new BlockStateText(blockId, changed);
    }

    @Override
    public String toString() {
        return format();
    }
}
