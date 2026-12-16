package com.pikselblok.pikselagent.packets;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.authlib.GameProfile;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import io.netty.buffer.ByteBuf;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Turns a packet's fields into bounded JSON by reflection. Runs on the Netty thread for every packet, so the output is
 * capped three ways: nesting depth, items per collection, and a node budget per packet. Chunk and light payloads are
 * omitted outright: they are the largest and most frequent packets and their bytes mean nothing to an agent.
 */
final class PacketFieldDescriber {
    static final int DEFAULT_MAX_DEPTH = 4;
    static final int DEFAULT_MAX_NODES = 200;
    static final int MAX_COLLECTION_ITEMS = 20;
    static final int MAX_STRING_CHARS = 256;

    private static final Set<Class<?>> OMITTED_HEAVY_CLASSES =
            Set.of(ClientboundLevelChunkPacketData.class, ClientboundLightUpdatePacketData.class);
    // Library internals: reflecting into them yields implementation noise, their toString is more readable.
    private static final List<String> OPAQUE_PACKAGE_PREFIXES = List.of(
            "java.", "javax.", "jdk.", "sun.", "com.sun.", "io.netty.", "com.google.", "it.unimi.", "org.apache.",
            "org.slf4j.", "org.joml.");

    private final int maxDepth;
    private final int maxNodes;

    PacketFieldDescriber() {
        this(DEFAULT_MAX_DEPTH, DEFAULT_MAX_NODES);
    }

    PacketFieldDescriber(int maxDepth, int maxNodes) {
        this.maxDepth = maxDepth;
        this.maxNodes = maxNodes;
    }

    /** Never throws: a failing describer falls back to toString, then to the class name. */
    JsonObject describe(Object root) {
        try {
            return describeFields(root, 0, new NodeBudget(maxNodes));
        } catch (RuntimeException | LinkageError failure) {
            JsonObject fallback = new JsonObject();
            fallback.addProperty("describeError", failure.toString());
            fallback.addProperty("toString", safeToString(root));
            return fallback;
        }
    }

    private JsonObject describeFields(Object value, int depth, NodeBudget budget) {
        JsonObject json = new JsonObject();
        for (Field field : ReflectedFieldCache.instanceFieldsOf(value.getClass())) {
            JsonElement fieldJson;
            try {
                fieldJson = describeValue(field.get(value), depth + 1, budget);
            } catch (ReflectiveOperationException | RuntimeException failure) {
                fieldJson = new JsonPrimitive("<error " + failure.getClass().getSimpleName() + ">");
            }
            json.add(field.getName(), fieldJson);
        }
        return json;
    }

    private JsonElement describeValue(@Nullable Object value, int depth, NodeBudget budget) {
        if (value == null) {
            return JsonNull.INSTANCE;
        }
        if (!budget.tryTake()) {
            return new JsonPrimitive("...");
        }
        if (value instanceof String text) {
            return new JsonPrimitive(capString(text));
        }
        if (value instanceof Boolean flag) {
            return new JsonPrimitive(flag);
        }
        if (value instanceof Number number) {
            return describeNumber(number);
        }
        if (value instanceof Character character) {
            return new JsonPrimitive(character.toString());
        }
        if (value instanceof Enum<?> enumValue) {
            return new JsonPrimitive(enumValue.name());
        }
        if (value instanceof Optional<?> optional) {
            return optional.isPresent() ? describeValue(optional.get(), depth, budget) : JsonNull.INSTANCE;
        }
        if (value instanceof OptionalInt optionalInt) {
            return optionalInt.isPresent() ? new JsonPrimitive(optionalInt.getAsInt()) : JsonNull.INSTANCE;
        }
        if (value instanceof OptionalLong optionalLong) {
            return optionalLong.isPresent() ? new JsonPrimitive(optionalLong.getAsLong()) : JsonNull.INSTANCE;
        }
        if (value instanceof OptionalDouble optionalDouble) {
            return optionalDouble.isPresent() ? describeNumber(optionalDouble.getAsDouble()) : JsonNull.INSTANCE;
        }
        if (value instanceof UUID || value instanceof Identifier || value instanceof BlockState || value instanceof Tag) {
            return new JsonPrimitive(capString(value.toString()));
        }
        if (value instanceof byte[] bytes) {
            return byteCount(bytes.length);
        }
        if (value instanceof ByteBuf buffer) {
            return byteCount(buffer.readableBytes());
        }
        JsonElement minecraftValue = describeMinecraftValue(value, depth, budget);
        if (minecraftValue != null) {
            return minecraftValue;
        }
        Class<?> type = value.getClass();
        if (type.isArray()) {
            return describeArray(value, depth, budget);
        }
        if (value instanceof Collection<?> collection) {
            return describeIterable(collection, collection.size(), depth, budget);
        }
        if (value instanceof Map<?, ?> map) {
            return describeMap(map, depth, budget);
        }
        if (OMITTED_HEAVY_CLASSES.contains(type)) {
            return new JsonPrimitive("<omitted " + type.getSimpleName() + ">");
        }
        if (type.isHidden() || type.isSynthetic() || type.isAnonymousClass()) {
            return new JsonPrimitive("<" + type.getName() + ">");
        }
        if (isOpaqueLibraryType(type)) {
            return new JsonPrimitive(capString(safeToString(value)));
        }
        if (depth >= maxDepth) {
            return new JsonPrimitive("<" + type.getSimpleName() + ">");
        }
        return describeFields(value, depth, budget);
    }

    private @Nullable JsonElement describeMinecraftValue(Object value, int depth, NodeBudget budget) {
        if (value instanceof Component component) {
            return new JsonPrimitive(capString(component.getString()));
        }
        if (value instanceof ResourceKey<?> resourceKey) {
            return new JsonPrimitive(resourceKey.identifier().toString());
        }
        if (value instanceof TagKey<?> tagKey) {
            return new JsonPrimitive("#" + tagKey.location());
        }
        if (value instanceof Holder<?> holder) {
            Optional<? extends ResourceKey<?>> key = holder.unwrapKey();
            if (key.isPresent()) {
                return new JsonPrimitive(key.get().identifier().toString());
            }
            return describeValue(holder.value(), depth + 1, budget);
        }
        if (value instanceof ItemStack stack) {
            if (stack.isEmpty()) {
                return new JsonPrimitive("empty");
            }
            JsonObject json = new JsonObject();
            json.addProperty("item", GameVersionBridge.itemId(stack));
            json.addProperty("count", stack.getCount());
            return json;
        }
        if (value instanceof Vec3i position) {
            return numberArray(position.getX(), position.getY(), position.getZ());
        }
        if (value instanceof Vec3 position) {
            return numberArray(position.x, position.y, position.z);
        }
        if (value instanceof GameProfile profile) {
            JsonObject json = new JsonObject();
            json.addProperty("id", String.valueOf(profile.id()));
            json.addProperty("name", profile.name());
            return json;
        }
        return null;
    }

    private JsonElement describeArray(Object array, int depth, NodeBudget budget) {
        int length = Array.getLength(array);
        List<Object> firstItems = new ArrayList<>(Math.min(length, MAX_COLLECTION_ITEMS));
        for (int index = 0; index < length && index < MAX_COLLECTION_ITEMS; index++) {
            firstItems.add(Array.get(array, index));
        }
        return describeIterable(firstItems, length, depth, budget);
    }

    // Small collections become a plain array; larger ones {"size": n, "first": [...]} so the agent sees the total.
    private JsonElement describeIterable(Iterable<?> items, int size, int depth, NodeBudget budget) {
        if (depth >= maxDepth) {
            return sizeOnly(size);
        }
        JsonArray array = new JsonArray();
        Iterator<?> iterator = items.iterator();
        while (iterator.hasNext() && array.size() < MAX_COLLECTION_ITEMS) {
            array.add(describeValue(iterator.next(), depth + 1, budget));
        }
        if (size <= MAX_COLLECTION_ITEMS) {
            return array;
        }
        JsonObject json = sizeOnly(size);
        json.add("first", array);
        return json;
    }

    private JsonElement describeMap(Map<?, ?> map, int depth, NodeBudget budget) {
        if (depth >= maxDepth) {
            return sizeOnly(map.size());
        }
        JsonObject entries = new JsonObject();
        int added = 0;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (added++ >= MAX_COLLECTION_ITEMS) {
                break;
            }
            entries.add(mapKeyText(entry.getKey(), budget), describeValue(entry.getValue(), depth + 1, budget));
        }
        if (map.size() <= MAX_COLLECTION_ITEMS) {
            return entries;
        }
        JsonObject json = sizeOnly(map.size());
        json.add("first", entries);
        return json;
    }

    private String mapKeyText(@Nullable Object key, NodeBudget budget) {
        // maxDepth forces nested objects to a one-line summary, so a key is always short text.
        JsonElement keyJson = describeValue(key, maxDepth, budget);
        return keyJson.isJsonPrimitive() ? keyJson.getAsString() : keyJson.toString();
    }

    private static JsonElement describeNumber(Number number) {
        if ((number instanceof Double || number instanceof Float) && !Double.isFinite(number.doubleValue())) {
            // Gson cannot write NaN or Infinity as strict JSON.
            return new JsonPrimitive(number.toString());
        }
        return new JsonPrimitive(number);
    }

    private static JsonArray numberArray(Number... numbers) {
        JsonArray array = new JsonArray();
        for (Number number : numbers) {
            array.add(describeNumber(number));
        }
        return array;
    }

    private static JsonObject byteCount(int count) {
        JsonObject json = new JsonObject();
        json.addProperty("bytes", count);
        return json;
    }

    private static JsonObject sizeOnly(int size) {
        JsonObject json = new JsonObject();
        json.addProperty("size", size);
        return json;
    }

    static String capString(String text) {
        return text.length() <= MAX_STRING_CHARS
                ? text
                : text.substring(0, MAX_STRING_CHARS) + "...(" + text.length() + " chars)";
    }

    private static String safeToString(Object value) {
        try {
            return capString(String.valueOf(value));
        } catch (RuntimeException failure) {
            return "<" + value.getClass().getName() + ">";
        }
    }

    private static boolean isOpaqueLibraryType(Class<?> type) {
        String name = type.getName();
        for (String prefix : OPAQUE_PACKAGE_PREFIXES) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static final class NodeBudget {
        private int remaining;

        NodeBudget(int remaining) {
            this.remaining = remaining;
        }

        boolean tryTake() {
            return remaining-- > 0;
        }
    }
}
