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
        json.addProperty("type", typeName(value));
        OptionDomainReader.read(option).describeInto(json);
        return json;
    }

    @Override
    public @Nullable String set(JsonElement value) {
        String problem = OptionDomainReader.read(option).problemWith(value);
        if (problem != null) {
            return problem;
        }
        Optional<T> rawValue = parseRawValue(value);
        DataResult<T> parsed = rawValue.isPresent() ? DataResult.success(rawValue.get()) : option.codec().parse(JsonOps.INSTANCE, value);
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

    // Numbers and booleans travel as the in-game value: some codecs store something else in options.txt (fov is
    // written as (fov - 70) / 40), which would not match the min/max the domain reports.
    @SuppressWarnings("unchecked")
    private Optional<T> parseRawValue(JsonElement value) {
        T current = option.get();
        if (!(value instanceof JsonPrimitive primitive)) {
            return Optional.empty();
        }
        if (current instanceof Integer && primitive.isNumber()) {
            double number = primitive.getAsDouble();
            return number == Math.rint(number) ? Optional.of((T) Integer.valueOf((int) number)) : Optional.empty();
        }
        if (current instanceof Double && primitive.isNumber()) {
            return Optional.of((T) Double.valueOf(primitive.getAsDouble()));
        }
        if (current instanceof Boolean && primitive.isBoolean()) {
            return Optional.of((T) Boolean.valueOf(primitive.getAsBoolean()));
        }
        return Optional.empty();
    }

    JsonElement currentValue() {
        T current = option.get();
        if (current instanceof Number number) {
            return new JsonPrimitive(number);
        }
        if (current instanceof Boolean bool) {
            return new JsonPrimitive(bool);
        }
        return option.codec().encodeStart(JsonOps.INSTANCE, option.get()).result().orElse(new JsonPrimitive(String.valueOf(option.get())));
    }

    private String typeName(JsonElement value) {
        T current = option.get();
        if (current instanceof Integer) {
            return "integer";
        }
        if (current instanceof Number) {
            return "number";
        }
        if (current instanceof Boolean) {
            return "boolean";
        }
        return value instanceof JsonPrimitive primitive && primitive.isNumber() ? "number" : "string";
    }
}
