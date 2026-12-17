package com.pikselblok.pikselagent.options;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/** A plain boolean field of Options that is not an OptionInstance (pauseOnLostFocus, advancedItemTooltips). */
final class BooleanFieldOptionEntry implements OptionEntry {
    private final String key;
    private final String category;
    private final BooleanSupplier getter;
    private final Consumer<Boolean> setter;

    BooleanFieldOptionEntry(String key, String category, BooleanSupplier getter, Consumer<Boolean> setter) {
        this.key = key;
        this.category = category;
        this.getter = getter;
        this.setter = setter;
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
        json.addProperty("value", getter.getAsBoolean());
        json.addProperty("type", "boolean");
        return json;
    }

    @Override
    public @Nullable String set(JsonElement value) {
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isBoolean()) {
            return "must be true or false";
        }
        setter.accept(primitive.getAsBoolean());
        return null;
    }
}
