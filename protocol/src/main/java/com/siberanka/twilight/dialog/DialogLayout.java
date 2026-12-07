/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

/** Wire hints shared by the pack compiler on Paper and the Geyser adapter on the session host. */
public final class DialogLayout {
    // Invisible even when the player uses the native form without the matching UI pack.
    public static final String PREFIX = "\u2063\u2060\u2063";
    // Distinct zero-width delimiters keep style hints out of localized text and command payloads.
    public static final String FOOTER = "\u2064\u2063\u2064";
    public static final String EXIT = "\u2064\u2060\u2064";
    public static final int MAX_COLUMNS = 4;

    public static String marker(int columns) {
        return PREFIX + "\u200B".repeat(columns) + "\u2063";
    }

    private DialogLayout() {}
}
