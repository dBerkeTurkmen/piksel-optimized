package com.pikselblok.pikseloptimized;

public enum SortMode {
    PLAYERS("Players"),
    RISING("Rising"),
    PING("Ping"),
    NAME("Name"),
    MANUAL("List order");

    public final String label;

    SortMode(String label) {
        this.label = label;
    }
}
