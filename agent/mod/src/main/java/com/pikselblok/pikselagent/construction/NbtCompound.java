package com.pikselblok.pikselagent.construction;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * An NBT compound read by {@link NbtCodec}. Values are Byte, Short, Integer, Long, Float, Double, byte[], String,
 * {@link NbtList}, NbtCompound, int[] or long[]. Getters throw IllegalArgumentException naming the missing field, so a
 * broken schematic file reports what is wrong.
 */
final class NbtCompound {
    private final Map<String, Object> entries = new LinkedHashMap<>();

    NbtCompound put(String key, Object value) {
        entries.put(key, value);
        return this;
    }

    boolean has(String key) {
        return entries.containsKey(key);
    }

    @Nullable Object get(String key) {
        return entries.get(key);
    }

    Set<Map.Entry<String, Object>> entrySet() {
        return entries.entrySet();
    }

    int size() {
        return entries.size();
    }

    int intValue(String key) {
        if (entries.get(key) instanceof Number number && !(number instanceof Float || number instanceof Double)) {
            return number.intValue();
        }
        throw missing(key, "integer");
    }

    int intValue(String key, int fallback) {
        return has(key) ? intValue(key) : fallback;
    }

    String string(String key) {
        if (entries.get(key) instanceof String text) {
            return text;
        }
        throw missing(key, "string");
    }

    NbtCompound compound(String key) {
        if (entries.get(key) instanceof NbtCompound compound) {
            return compound;
        }
        throw missing(key, "compound");
    }

    @Nullable NbtCompound optionalCompound(String key) {
        return entries.get(key) instanceof NbtCompound compound ? compound : null;
    }

    NbtList list(String key) {
        if (entries.get(key) instanceof NbtList list) {
            return list;
        }
        throw missing(key, "list");
    }

    byte[] byteArray(String key) {
        if (entries.get(key) instanceof byte[] bytes) {
            return bytes;
        }
        throw missing(key, "byte array");
    }

    int[] intArray(String key) {
        if (entries.get(key) instanceof int[] ints) {
            return ints;
        }
        throw missing(key, "int array");
    }

    long[] longArray(String key) {
        if (entries.get(key) instanceof long[] longs) {
            return longs;
        }
        throw missing(key, "long array");
    }

    private static IllegalArgumentException missing(String key, String type) {
        return new IllegalArgumentException("NBT field " + key + " is missing or not a " + type);
    }
}
