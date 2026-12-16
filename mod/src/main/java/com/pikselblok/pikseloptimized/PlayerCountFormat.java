package com.pikselblok.pikseloptimized;

import java.util.Locale;

public final class PlayerCountFormat {
    private PlayerCountFormat() {}

    public static String compact(int players) {
        if (players < 1000) {
            return Integer.toString(players);
        }
        if (players < 10_000) {
            return String.format(Locale.ROOT, "%.1fK", players / 1000.0);
        }
        return (players / 1000) + "K";
    }

    // The biggest real server (Hypixel) peaks well under this; above it, or above twice the server's maximum
    // (VIP slots can push a full server slightly past it),
    // the server sends a decorative number (e.g. 67676767/100) that would top every sort and tab total.
    private static final int MAX_PLAUSIBLE_ONLINE = 500_000;

    public static boolean isPlausible(int online, int max) {
        return online <= MAX_PLAUSIBLE_ONLINE && (max <= 0 || online <= 2L * max);
    }
}
