/* Copyright (c) 2026 siberanka. Twilight License (PolyForm Noncommercial 1.0.0 + terms), see LICENSE. */
package com.siberanka.twilight.source;

import com.google.gson.*;
import java.io.IOException;
import java.util.*;

/** Selects pack overlays in declaration order, independent of ZIP/filesystem order. */
final class PackOverlays {
    private final String prefix;
    private final List<String> active;
    private final boolean declared;

    private PackOverlays(String prefix, List<String> active, boolean declared) {
        this.prefix = prefix;
        this.active = active;
        this.declared = declared;
    }

    /** Only deterministic metadata failures may be isolated by the compiler. */
    static final class MetadataException extends IOException {
        MetadataException(String message) { super(message); }
    }

    static PackOverlays read(Map<String, ResourceIndex.Asset> entries, ResourceIndex.PackFormatSupplier format, ContentSource.Kind kind) throws IOException {
        List<String> metadata = entries.keySet().stream()
                .filter(path -> path.equals("pack.mcmeta") || path.endsWith("/pack.mcmeta"))
                .sorted(Comparator.comparingInt(String::length).thenComparing(String::compareTo)).toList();
        if (metadata.isEmpty()) return new PackOverlays("", List.of(), false);
        String path = metadata.getFirst();
        ResourceIndex.Asset asset = entries.get(path);
        String location = asset.source().path() + "!/" + path;
        // A disk read or vanilla-format lookup failure is not malformed metadata.
        String json = asset.readUtf8();
        List<Overlay> parsed = new ArrayList<>();
        Set<String> directories = new HashSet<>();
        int index = -1;
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (!root.has("overlays")) return new PackOverlays("", List.of(), false);
            JsonArray overlays = root.getAsJsonObject("overlays").getAsJsonArray("entries");
            if (overlays == null || overlays.isEmpty()) return new PackOverlays("", List.of(), false);
            for (JsonElement value : overlays) {
                index++;
                JsonObject entry = value.getAsJsonObject();
                JsonElement name = entry.get("directory");
                if (name == null || !name.isJsonPrimitive() || !name.getAsJsonPrimitive().isString())
                    throw new IllegalArgumentException("directory must be a string: " + describe(name));
                String directory = name.getAsString();
                if (!directory.matches("[a-zA-Z0-9_.-]+") || directory.equals(".") || directory.equals("..") || !directories.add(directory)) {
                    throw new IllegalArgumentException("Invalid or duplicate overlay directory: " + describe(name));
                }
                ResourceIndex.PackFormat min, max;
                if (entry.has("min_format") || entry.has("max_format")) {
                    min = parse(entry.get("min_format"), false, "min_format");
                    max = parse(entry.get("max_format"), true, "max_format");
                } else {
                    JsonElement range = entry.get("formats");
                    if (range == null) throw new IllegalArgumentException("Missing formats");
                    if (range.isJsonObject()) {
                        min = parse(range.getAsJsonObject().get("min_inclusive"), false, "formats.min_inclusive");
                        max = parse(range.getAsJsonObject().get("max_inclusive"), true, "formats.max_inclusive");
                    } else if (range.isJsonArray()) {
                        JsonArray pair = range.getAsJsonArray();
                        if (pair.size() != 2) throw new IllegalArgumentException("formats must be a two-endpoint range: " + describe(range));
                        min = parse(pair.get(0), false, "formats[0]");
                        max = parse(pair.get(1), true, "formats[1]");
                    } else {
                        min = parse(range, false, "formats");
                        max = parse(range, true, "formats");
                    }
                }
                if (min.compareTo(max) > 0) throw new IllegalArgumentException("Reversed overlay range: " + directory);
                parsed.add(new Overlay(directory, min, max));
            }
        } catch (RuntimeException failure) {
            throw new MetadataException("Invalid pack overlay metadata: " + location
                    + (index < 0 ? "" : " overlays.entries[" + index + "]")
                    + ": " + failure.getMessage());
        }
        ResourceIndex.PackFormat selected = format.get(kind);
        List<String> active = new ArrayList<>();
        for (Overlay overlay : parsed) {
            if (selected.compareTo(overlay.min()) >= 0 && selected.compareTo(overlay.max()) <= 0)
                active.add(overlay.directory());
        }
        return new PackOverlays(path.substring(0, path.length() - "pack.mcmeta".length()), List.copyOf(active), true);
    }

    private record Overlay(String directory, ResourceIndex.PackFormat min, ResourceIndex.PackFormat max) {}

    private static ResourceIndex.PackFormat parse(JsonElement value, boolean upper, String field) {
        if (value != null && value.isJsonArray()) {
            JsonArray parts = value.getAsJsonArray();
            if (parts.size() == 1) {
                int major = integer(parts.get(0), field + "[0]");
                return new ResourceIndex.PackFormat(major, upper ? Integer.MAX_VALUE : 0);
            }
            if (parts.size() == 2) return new ResourceIndex.PackFormat(integer(parts.get(0), field + "[0]"), integer(parts.get(1), field + "[1]"));
            throw invalid(field, value);
        }
        // Tolerate dotted numeric/string endpoints from pack generators without
        // floating-point rounding. Mojang documents integer and array endpoints.
        if (value != null && value.isJsonPrimitive() && !value.getAsJsonPrimitive().isBoolean()) {
            String raw = value.getAsString();
            if (raw.matches("[0-9]+\\.[0-9]+")) {
                String[] parts = raw.split("\\.", -1);
                return new ResourceIndex.PackFormat(component(parts[0], field, value), component(parts[1], field, value));
            }
        }
        return new ResourceIndex.PackFormat(integer(value, field), upper ? Integer.MAX_VALUE : 0);
    }

    private static int integer(JsonElement value, String field) {
        if (value == null || !value.isJsonPrimitive() || value.getAsJsonPrimitive().isBoolean())
            throw invalid(field, value);
        String raw = value.getAsString();
        if (!raw.matches("[0-9]+")) throw invalid(field, value);
        return component(raw, field, value);
    }

    private static int component(String raw, String field, JsonElement value) {
        try { return Integer.parseInt(raw); }
        catch (NumberFormatException failure) { throw invalid(field, value); }
    }

    private static IllegalArgumentException invalid(String field, JsonElement value) {
        return new IllegalArgumentException("Invalid pack format number at " + field + ": " + describe(value));
    }

    private static String describe(JsonElement value) {
        String text = String.valueOf(value);
        return text.length() > 160 ? text.substring(0, 160) + "..." : text;
    }

    int order(String original) {
        if (!declared) return 0;
        if (!original.startsWith(prefix)) return -1;
        String path = original.substring(prefix.length());
        if (path.startsWith("assets/") || path.startsWith("data/")) return 0;
        for (int i = active.size() - 1; i >= 0; i--) if (path.startsWith(active.get(i) + "/")) return i + 1;
        return -1;
    }
}
