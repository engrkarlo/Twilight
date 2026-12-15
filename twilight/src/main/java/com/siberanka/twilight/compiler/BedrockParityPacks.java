/*
 * Copyright (c) 2026 siberanka.
 * Licensed under the Twilight License (PolyForm Noncommercial 1.0.0 with additional terms); see LICENSE.
 */
package com.siberanka.twilight.compiler;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Merges bundled Bedrock pack assets from the plugin JAR into Twilight's generated pack.
 * The original .mcpack archives live in /bedrock-parity and are never extracted to disk.
 */
final class BedrockParityPacks {
    private static final String ROOT = "/bedrock-parity/";
    private BedrockParityPacks() {}

    static void merge(Map<String, byte[]> files, boolean smallCaps, boolean noRedScores,
                      boolean flatPanes, List<String> notices) throws IOException {
        if (smallCaps) mergeArchive("GeyserFontFixer.Fidelity.mcpack", files, (name, bytes) -> {
            if (name.startsWith("font/") || name.startsWith("texts/")) files.put(name, bytes);
            else if (name.equals("LICENSE")) files.put("licenses/geyser-font-fixer/LICENSE", bytes);
            else if (name.equals("CREDITS")) files.put("licenses/geyser-font-fixer/CREDITS", bytes);
        });
        if (noRedScores) mergeArchive("NoRedScoreboardNumbers.mcpack", files, (name, bytes) -> {
            if (name.equals("ui/scoreboards.json")) mergeUi(bytes, name, files, notices);
        });
        if (flatPanes) mergeArchive("flat_glass_panes.mcpack", files, (name, bytes) -> {
            if (name.startsWith("ui/") && name.endsWith(".json")) mergeUi(bytes, name, files, notices);
        });
    }

    @FunctionalInterface
    private interface AssetConsumer { void accept(String name, byte[] bytes) throws IOException; }

    private static void mergeArchive(String archive, Map<String, byte[]> files, AssetConsumer consumer) throws IOException {
        try (InputStream resource = BedrockParityPacks.class.getResourceAsStream(ROOT + archive)) {
            if (resource == null) throw new IOException("Bundled Bedrock pack is missing from the plugin JAR: " + archive);
            try (ZipInputStream zip = new ZipInputStream(resource)) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    String name = entry.getName();
                    if (entry.isDirectory() || name.startsWith("__MACOSX/") || name.contains("/._") || name.startsWith("._")) continue;
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    zip.transferTo(output);
                    consumer.accept(name, output.toByteArray());
                }
            }
        }
    }

    private static void mergeUi(byte[] patchBytes, String target, Map<String, byte[]> files, List<String> notices) throws IOException {
        JsonObject patch;
        try { patch = JsonParser.parseString(new String(patchBytes, StandardCharsets.UTF_8)).getAsJsonObject(); }
        catch (RuntimeException e) { throw new IOException("Invalid bundled Bedrock UI JSON: " + target, e); }
        JsonObject merged;
        try {
            merged = files.containsKey(target)
                    ? JsonParser.parseString(new String(files.get(target), StandardCharsets.UTF_8)).getAsJsonObject()
                    : new JsonObject();
        } catch (RuntimeException e) { throw new IOException("Twilight generated invalid UI JSON before merging: " + target, e); }
        deepMerge(merged, patch);
        files.put(target, merged.toString().getBytes(StandardCharsets.UTF_8));
        notices.add("Bundled Bedrock UI patch merged: " + target);
    }

    private static void deepMerge(JsonObject target, JsonObject patch) {
        for (Map.Entry<String, JsonElement> entry : patch.entrySet()) {
            JsonElement existing = target.get(entry.getKey());
            if (existing != null && existing.isJsonObject() && entry.getValue().isJsonObject())
                deepMerge(existing.getAsJsonObject(), entry.getValue().getAsJsonObject());
            else target.add(entry.getKey(), entry.getValue().deepCopy());
        }
    }
}
