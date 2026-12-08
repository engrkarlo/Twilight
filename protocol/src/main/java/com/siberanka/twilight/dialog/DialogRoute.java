/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.io.IOException;
import java.nio.file.Path;
import java.util.zip.ZipFile;

/** Shared pack/runtime wire revision. No user content is encoded in the route. */
public final class DialogRoute {
    public static final String MARKER = "tw:dialog:v2:";
    public static final String LOCKED = "tw:dialog:locked:v2:";
    public static final String INDEX = "twilight/dialog-ui-v2.json";
    public static final String UI = "ui/server_form.json";

    private DialogRoute() {}

    public static boolean inPack(Path path) {
        if (path == null) return false;
        try (var zip = new ZipFile(path.toFile())) {
            return zip.getEntry(INDEX) != null && zip.getEntry(UI) != null;
        } catch (IOException | RuntimeException unavailable) {
            return false;
        }
    }
}
