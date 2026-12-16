package com.pikselblok.pikselagent.macro;

import com.google.gson.Gson;
import com.google.gson.JsonElement;

/** Gson's JsonParser carries Error Prone annotations that are missing here, which -Werror turns into a failure. */
final class TestJson {
    private static final Gson GSON = new Gson();

    private TestJson() {}

    static JsonElement parse(String text) {
        return GSON.fromJson(text, JsonElement.class);
    }
}
