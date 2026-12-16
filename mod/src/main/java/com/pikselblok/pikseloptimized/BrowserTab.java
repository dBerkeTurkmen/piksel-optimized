package com.pikselblok.pikseloptimized;

public enum BrowserTab {
    ALL("All"),
    /** Shows the region picked in its drop-down; the label is that region's name. */
    REGION("Region"),
    FAVORITES("Favorites"),
    RECENT("Recent"),
    LOCAL("Local");

    public final String label;

    BrowserTab(String label) {
        this.label = label;
    }
}
