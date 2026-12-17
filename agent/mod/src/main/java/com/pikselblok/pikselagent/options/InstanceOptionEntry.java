package com.pikselblok.pikselagent.options;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.OptionInstance;
import org.jspecify.annotations.Nullable;

/** An option stored in an {@link OptionInstance}; values travel as the JSON its own codec writes to options.txt. */
final class InstanceOptionEntry<T> implements OptionEntry {
    private final String key;
    private final String category;
    private final OptionInstance<T> option;

    InstanceOptionEntry(String key, String category, OptionInstance<T> option) {
        this.key = key;
        this.category = category;
        this.option = option;
    }

    @Override
    public String key() {
        return key;
    }

    @Override
    public String category() {
        return category;
    }

    @Override
    public JsonObject describe() {
        JsonObject json = new JsonObject();
        json.addProperty("key", key);
        json.addProperty("category", category);
        JsonElement value = currentValue();
        json.add("value", value);
        json.addProperty("type", jsonTypeName(value));
        OptionDomainReader.read(option).describeInto(json);
        return json;
    }

    @Override
    public @Nullable String set(JsonElement value) {
        String problem = OptionDomainReader.read(option).problemWith(value);
        if (problem != null) {
            return problem;
        }
        DataResult<T> parsed = option.codec().parse(JsonOps.INSTANCE, value);
        Optional<T> parsedValue = parsed.result();
        if (parsedValue.isEmpty()) {
            return parsed.error().map(DataResult.Error::message).orElse("not a valid value");
        }
        // The game's own validator (hardware limits of the render distance, for one) is package-private before 26.2.
        // set() answers an illegal value by resetting to the default, which shows up as a different value afterwards.
        T previous = option.get();
        option.set(parsedValue.get());
        if (!Objects.equals(option.get(), parsedValue.get())) {
            option.set(previous);
            return "the game does not accept " + value + " for " + key + " right now";
        }
        return null;
    }

    JsonElement currentValue() {
        return option.codec().encodeStart(JsonOps.INSTANCE, option.get()).result().orElse(new JsonPrimitive(String.valueOf(option.get())));
    }

    static String jsonTypeName(JsonElement value) {
        if (value instanceof JsonPrimitive primitive) {
            if (primitive.isBoolean()) {
                return "boolean";
            }
            if (primitive.isNumber()) {
                return primitive.getAsDouble() == Math.rint(primitive.getAsDouble()) ? "integer" : "number";
            }
        }
        return "string";
    }
}
