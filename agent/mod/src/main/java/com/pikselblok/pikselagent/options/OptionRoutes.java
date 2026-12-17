package com.pikselblok.pikselagent.options;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

public final class OptionRoutes {
    private OptionRoutes() {}

    public static void register(RouteTable table) {
        Minecraft minecraft = Minecraft.getInstance();
        table.register("/options",
                "Read the game options. Returns {options:[{key, category, value, type, allowed or min/max}],"
                        + " keys:[{mapping, key, defaultKey, isDefault}]}: video (renderDistance, simulationDistance,"
                        + " fov, gamma, guiScale, maxFps, enableVsync, fullscreen, graphicsPreset, ...), sound (one"
                        + " soundCategory_<source> volume 0-1 each), controls (mouseSensitivity, toggleSprint,"
                        + " pauseOnLostFocus, ...), chat, accessibility, and every key mapping with its bound key."
                        + " Keys are the options.txt names; values use the options.txt JSON form. Change with"
                        + " /options/set and /keys/bind. Some options that exist only in certain releases are not"
                        + " listed.",
                JsonSchema.object()
                        .stringEnum("section", "What to return, default all", false, "all", "options", "keys")
                        .string("filter", "Case-insensitive substring of the option key or mapping name", false)
                        .build(),
                true,
                request -> ClientThread.call(() -> {
                    String section = request.optionalString("section", "all");
                    String filter = request.optionalString("filter", "").toLowerCase(Locale.ROOT);
                    Options options = minecraft.options;
                    JsonObject json = new JsonObject();
                    if (!section.equals("keys")) {
                        JsonArray entries = new JsonArray();
                        for (OptionEntry entry : new OptionTable(options).all()) {
                            if (entry.key().toLowerCase(Locale.ROOT).contains(filter)) {
                                entries.add(entry.describe());
                            }
                        }
                        json.add("options", entries);
                    }
                    if (!section.equals("options")) {
                        json.add("keys", KeyBindings.describe(options, filter));
                    }
                    return json;
                }));
        table.register("/options/set",
                "Change game options in memory (they apply at once, like the settings screens) and optionally write"
                        + " options.txt. values maps option key to value, e.g. {\"renderDistance\": 8, \"fov\": 90,"
                        + " \"maxFps\": 60, \"soundCategory_master\": 0.5, \"toggleSprint\": true}; see /options for"
                        + " keys, types and allowed values. Each key is checked on its own: returns {results:{key:"
                        + " {ok:true,value} or {ok:false,error}}, saved}. Valid keys are applied even if others fail."
                        + " save defaults to false (options.txt untouched).",
                JsonSchema.object()
                        .anyObject("values", "Object of option key to new value", true)
                        .bool("save", "Also write options.txt (default false)", false)
                        .build(),
                false,
                request -> {
                    JsonElement values = request.requiredJson("values");
                    if (!values.isJsonObject()) {
                        throw new IllegalArgumentException("values must be an object of option key to value");
                    }
                    boolean save = request.optionalBoolean("save", false);
                    return ClientThread.call(() -> applyValues(minecraft.options, values.getAsJsonObject(), save));
                });
        table.register("/keys/bind",
                "Rebind a key mapping (same effect as the Controls screen). mapping is a name from /options keys,"
                        + " e.g. key.inventory or just inventory; key is key.keyboard.<name> (e.g. key.keyboard.f,"
                        + " key.keyboard.left.shift), key.mouse.left / key.mouse.4, the short form f or mouse.left,"
                        + " or none to unbind. Returns the new binding and other mappings now sharing the key."
                        + " save defaults to false.",
                JsonSchema.object()
                        .string("mapping", "Key mapping name, e.g. key.inventory", true)
                        .string("key", "Key name, or none to unbind", true)
                        .bool("save", "Also write options.txt (default false)", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> {
                    JsonObject json = KeyBindings.bind(
                            minecraft.options, request.requiredString("mapping"), request.requiredString("key"));
                    boolean save = request.optionalBoolean("save", false);
                    if (save) {
                        minecraft.options.save();
                    }
                    json.addProperty("saved", save);
                    return json;
                }));
    }

    private static JsonObject applyValues(Options options, JsonObject values, boolean save) {
        OptionTable optionTable = new OptionTable(options);
        JsonObject results = new JsonObject();
        for (Map.Entry<String, JsonElement> requested : values.entrySet()) {
            JsonObject result = new JsonObject();
            OptionEntry entry = optionTable.find(requested.getKey());
            String problem = entry == null ? "unknown option; see /options" : entry.set(requested.getValue());
            result.addProperty("ok", problem == null);
            if (problem != null) {
                result.addProperty("error", problem);
            } else if (entry != null) {
                result.add("value", entry.describe().get("value"));
            }
            results.add(requested.getKey(), result);
        }
        if (save) {
            options.save();
        }
        JsonObject json = new JsonObject();
        json.add("results", results);
        json.addProperty("saved", save);
        return json;
    }
}
