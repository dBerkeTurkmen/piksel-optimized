package com.pikselblok.pikselagent.options;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jspecify.annotations.Nullable;

/** One settable game option, addressed by its options.txt key. Client thread only. */
interface OptionEntry {
    String key();

    String category();

    /** {key, category, value, type, and allowed or min/max}. */
    JsonObject describe();

    /** Applies the value; returns null on success or the reason it was refused. */
    @Nullable String set(JsonElement value);
}
