package com.pikselblok.pikselagent.server;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/** Servers sometimes send legacy section-sign colour codes inside plain literal text; Component#getString keeps them. */
final class PlainText {
    private static final Pattern LEGACY_FORMATTING_CODE = Pattern.compile("\u00a7[0-9a-fk-orA-FK-OR]");

    private PlainText() {}

    static String strip(String text) {
        return LEGACY_FORMATTING_CODE.matcher(text).replaceAll("").strip();
    }

    static List<String> nonBlankLines(String text) {
        return Arrays.stream(strip(text).split("\\R")).map(String::strip).filter(line -> !line.isEmpty()).toList();
    }
}
