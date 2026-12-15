/*
 * Copyright (c) 2026 siberanka.
 * Licensed under the Twilight License (PolyForm Noncommercial 1.0.0 with additional terms); see LICENSE.
 */
package com.siberanka.twilight.compiler;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Merges optional Bedrock UI/font pack assets into Twilight's generated pack. */
final class BedrockParityPacks {
    private BedrockParityPacks() {}
    static void merge(Path root, Map<String, byte[]> files, boolean smallCaps, boolean noRedScores,
                      boolean flatPanes, List<String> notices) throws IOException {
        if (smallCaps) {
            copyTree(root.resolve("geyser-font-fixer/font"), "font", files);
            copyTree(root.resolve("geyser-font-fixer/texts"), "texts", files);
            for (String name : List.of("CREDITS", "LICENSE")) {
                Path notice = root.resolve("geyser-font-fixer").resolve(name);
                if (!Files.isRegularFile(notice)) throw new IOException("Missing GeyserFontFixer " + name);
                files.put(name.equals("LICENSE") ? "licenses/geyser-font-fixer/LICENSE" : "licenses/geyser-font-fixer/CREDITS",
                        Files.readAllBytes(notice));
            }
        }
        if (noRedScores) mergeUi(root.resolve("no-red-scoreboard-numbers/ui/scoreboards.json"), "ui/scoreboards.json", files, notices);
        if (flatPanes) for (String name : List.of("stonecutter_screen.json", "ui_common.json", "trade_2_screen.json", "chat_screen.json"))
            mergeUi(root.resolve("flat-glass-panes/ui").resolve(name), "ui/" + name, files, notices);
    }
    private static void copyTree(Path source, String target, Map<String, byte[]> files) throws IOException {
        if (!Files.isDirectory(source)) throw new IOException("Missing enabled Bedrock font assets: " + source);
        try (var paths = Files.walk(source)) {
            for (Path path : paths.filter(Files::isRegularFile).toList())
                files.put(target + "/" + source.relativize(path).toString().replace('\\', '/'), Files.readAllBytes(path));
        }
    }
    private static void mergeUi(Path source, String target, Map<String, byte[]> files, List<String> notices) throws IOException {
        if (!Files.isRegularFile(source)) throw new IOException("Missing enabled Bedrock UI patch: " + source);
        JsonObject patch;
        try { patch = JsonParser.parseString(Files.readString(source, StandardCharsets.UTF_8)).getAsJsonObject(); }
        catch (RuntimeException e) { throw new IOException("Invalid UI patch " + source, e); }
        JsonObject merged = files.containsKey(target)
                ? JsonParser.parseString(new String(files.get(target), StandardCharsets.UTF_8)).getAsJsonObject() : new JsonObject();
        deepMerge(merged, patch);
        files.put(target, merged.toString().getBytes(StandardCharsets.UTF_8));
        notices.add("Bedrock UI patch merged: " + target);
    }
    private static void deepMerge(JsonObject target, JsonObject patch) {
        for (Map.Entry<String, JsonElement> e : patch.entrySet()) {
            JsonElement old = target.get(e.getKey());
            if (old != null && old.isJsonObject() && e.getValue().isJsonObject()) deepMerge(old.getAsJsonObject(), e.getValue().getAsJsonObject());
            else target.add(e.getKey(), e.getValue().deepCopy());
        }
    }
}
