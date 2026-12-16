package com.pikselblok.pikselagent;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** Builds the JSON Schema of a route's parameters (an object with typed properties). */
public final class JsonSchema {
    private final JsonObject properties = new JsonObject();
    private final JsonArray required = new JsonArray();

    private JsonSchema() {}

    public static JsonSchema object() {
        return new JsonSchema();
    }

    public static JsonObject empty() {
        return object().build();
    }

    public JsonSchema string(String name, String description, boolean isRequired) {
        return property(name, "string", description, isRequired);
    }

    public JsonSchema integer(String name, String description, boolean isRequired) {
        return property(name, "integer", description, isRequired);
    }

    public JsonSchema number(String name, String description, boolean isRequired) {
        return property(name, "number", description, isRequired);
    }

    public JsonSchema bool(String name, String description, boolean isRequired) {
        return property(name, "boolean", description, isRequired);
    }

    public JsonSchema stringEnum(String name, String description, boolean isRequired, String... values) {
        JsonObject property = typed("string", description);
        JsonArray allowed = new JsonArray();
        for (String value : values) {
            allowed.add(value);
        }
        property.add("enum", allowed);
        return add(name, property, isRequired);
    }

    /** An array whose items are {@code itemType} ("string", "integer", "number", "boolean" or "object"). */
    public JsonSchema array(String name, String itemType, String description, boolean isRequired) {
        JsonObject property = typed("array", description);
        JsonObject items = new JsonObject();
        items.addProperty("type", itemType);
        property.add("items", items);
        return add(name, property, isRequired);
    }

    /** A free-form JSON object. */
    public JsonSchema anyObject(String name, String description, boolean isRequired) {
        return property(name, "object", description, isRequired);
    }

    public JsonObject build() {
        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");
        schema.add("properties", properties.deepCopy());
        if (!required.isEmpty()) {
            schema.add("required", required.deepCopy());
        }
        return schema;
    }

    private JsonSchema property(String name, String type, String description, boolean isRequired) {
        return add(name, typed(type, description), isRequired);
    }

    private JsonSchema add(String name, JsonObject property, boolean isRequired) {
        properties.add(name, property);
        if (isRequired) {
            required.add(name);
        }
        return this;
    }

    private static JsonObject typed(String type, String description) {
        JsonObject property = new JsonObject();
        property.addProperty("type", type);
        property.addProperty("description", description);
        return property;
    }
}
