package com.pikselblok.pikseloptimized;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** A release number such as 1.8.9, 1.21.11 or 26.4; "x" parts (1.21.x) count as the lowest or highest patch. */
public record MinecraftVersion(int major, int minor, int patch) implements Comparable<MinecraftVersion> {
    public static final int ANY_PATCH = 99;
    // 1.x releases, and the year-based numbering that followed 1.21.11 (26.1, 26.4 ...).
    static final Pattern VERSION = Pattern.compile("\\b(1|2[5-9])\\.(\\d{1,2}|x)(?:\\.(\\d{1,2}|x))?\\b");

    public static @Nullable MinecraftVersion parse(String text) {
        Matcher matcher = VERSION.matcher(text);
        return matcher.find() ? fromMatch(matcher, false) : null;
    }

    static MinecraftVersion fromMatch(Matcher matcher, boolean wildcardIsHighest) {
        int wildcard = wildcardIsHighest ? ANY_PATCH : 0;
        int major = Integer.parseInt(matcher.group(1));
        String minor = matcher.group(2);
        String patch = matcher.group(3);
        return new MinecraftVersion(
                major,
                minor.equals("x") ? wildcard : Integer.parseInt(minor),
                patch == null ? 0 : patch.equals("x") ? wildcard : Integer.parseInt(patch));
    }

    @Override
    public int compareTo(MinecraftVersion other) {
        if (major != other.major) {
            return Integer.compare(major, other.major);
        }
        if (minor != other.minor) {
            return Integer.compare(minor, other.minor);
        }
        return Integer.compare(patch, other.patch);
    }

    @Override
    public String toString() {
        String minorText = minor == ANY_PATCH ? "x" : Integer.toString(minor);
        if (patch == 0) {
            return major + "." + minorText;
        }
        return major + "." + minorText + "." + (patch == ANY_PATCH ? "x" : Integer.toString(patch));
    }
}
