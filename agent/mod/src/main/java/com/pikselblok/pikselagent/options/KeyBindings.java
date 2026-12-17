package com.pikselblok.pikselagent.options;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;

/** Lists and rebinds key mappings. Client thread only. */
final class KeyBindings {
    private KeyBindings() {}

    static JsonArray describe(Options options, String filter) {
        JsonArray mappings = new JsonArray();
        for (KeyMapping mapping : options.keyMappings) {
            if (!mapping.getName().toLowerCase(Locale.ROOT).contains(filter)) {
                continue;
            }
            JsonObject json = new JsonObject();
            json.addProperty("mapping", mapping.getName());
            json.addProperty("key", mapping.saveString());
            json.addProperty("defaultKey", mapping.getDefaultKey().getName());
            json.addProperty("isDefault", mapping.isDefault());
            mappings.add(json);
        }
        return mappings;
    }

    static JsonObject bind(Options options, String mappingName, String keyName) {
        KeyMapping mapping = find(options, mappingName);
        InputConstants.Key key = parseKey(keyName);
        mapping.setKey(key);
        KeyMapping.resetMapping();
        JsonObject json = new JsonObject();
        json.addProperty("mapping", mapping.getName());
        json.addProperty("key", mapping.saveString());
        JsonArray conflicts = new JsonArray();
        for (KeyMapping other : options.keyMappings) {
            if (other != mapping && !key.equals(InputConstants.UNKNOWN) && other.saveString().equals(mapping.saveString())) {
                conflicts.add(other.getName());
            }
        }
        json.add("alsoBoundTo", conflicts);
        return json;
    }

    private static KeyMapping find(Options options, String name) {
        for (KeyMapping mapping : options.keyMappings) {
            if (mapping.getName().equals(name) || mapping.getName().equals("key." + name)) {
                return mapping;
            }
        }
        throw new IllegalArgumentException("unknown key mapping " + name + "; names are listed by /options (keys)");
    }

    /** Accepts "key.keyboard.e", "key.mouse.left", the short forms "e" and "mouse.left", and "none" to unbind. */
    static InputConstants.Key parseKey(String text) {
        String lower = text.strip().toLowerCase(Locale.ROOT);
        if (lower.equals("none") || lower.equals("unbound") || lower.equals("key.keyboard.unknown")) {
            return InputConstants.UNKNOWN;
        }
        String full = lower.startsWith("key.") ? lower : lower.startsWith("mouse.") ? "key." + lower : "key.keyboard." + lower;
        try {
            return InputConstants.getKey(full);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "unknown key " + text + "; use names like key.keyboard.e, key.keyboard.left.shift, key.mouse.left or none");
        }
    }
}
