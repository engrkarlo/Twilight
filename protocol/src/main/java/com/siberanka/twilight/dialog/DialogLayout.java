/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

/** Presentation-only wire hints; the UI strips them before drawing any text. */
public final class DialogLayout {
    public static final String PREFIX = "[tw:dialog:v2:";
    public static final String EXIT = "[tw:exit:v2]";
    public static final int MAX_COLUMNS = 4;

    public static String marker(int columns) { return route("grid", columns); }
    public static String footerMarker(int columns) { return route("footer", columns); }
    public static String exitMarker(int columns) { return route("exit", columns); }
    public static String inputMarker() { return PREFIX + "input]"; }
    private static String route(String mode, int columns) {
        if (columns < 1 || columns > MAX_COLUMNS) throw new IllegalArgumentException("columns");
        return PREFIX + mode + columns + "]";
    }
    public static String locked(String marker) {
        return marker.substring(0, marker.length() - 1) + ":locked]";
    }
    private DialogLayout() {}
}
