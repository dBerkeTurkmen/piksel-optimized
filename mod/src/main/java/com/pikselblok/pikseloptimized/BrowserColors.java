package com.pikselblok.pikseloptimized;

/** ARGB colors of the browser screen, in one place so the panels stay consistent. */
final class BrowserColors {
    static final int TEXT = 0xFFFFFFFF;
    static final int TEXT_DIM = 0xFFA8A8A8;
    static final int TEXT_FAINT = 0xFF707070;
    static final int ACCENT = 0xFF5FD3FF;
    static final int GOOD = 0xFF55FF55;
    static final int BAD = 0xFFFF5555;
    static final int WARN = 0xFFFFAA00;
    static final int FAVORITE = 0xFFFFD54F;
    static final int PANEL = 0x90000000;
    static final int ROW_HOVER = 0x28FFFFFF;
    static final int ROW_SELECTED = 0x48FFFFFF;
    static final int OUTLINE = 0xFF8A8A8A;
    static final int TAB_UNDERLINE = 0xFF5FD3FF;
    static final int CHIP = 0x50000000;
    static final int CHIP_ACTIVE = 0x705FD3FF;
    static final int POPUP_BACKGROUND = 0xF0101418;
    static final int POPUP_BORDER = 0xFF5A6470;
    static final int GRAPH_BAR = 0xFF4FA3C7;
    static final int GRAPH_BASE = 0x40FFFFFF;
    static final int SCROLLBAR = 0x80FFFFFF;

    private BrowserColors() {}

    static int ping(long pingMillis) {
        if (pingMillis < 150) {
            return GOOD;
        }
        if (pingMillis < 300) {
            return 0xFFC8FF55;
        }
        if (pingMillis < 600) {
            return WARN;
        }
        return BAD;
    }
}
