/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** A native trident entity keeps its physics and selects geometry from its carried item. */
final class TridentProjectiles {
    static final String PROPERTY = "twilight:trident_variant";
    static final String CATALOG = "twilight/trident-projectiles.json";
    private static final String ENTITY = "entity/thrown_trident.entity.json";
    private static final String CONTROLLER = "controller.render.twilight.trident_projectile";
    private record Variant(String selector, String safe, JsonObject geometry, byte[] texture) {}
    private final Map<String, Variant> variants = new TreeMap<>();

    void add(ItemCandidate candidate, String safe, JsonObject geometry, byte[] texture) {
        String selector = candidate.customModelData().isPresent() ? "cmd=" + candidate.customModelData().getAsInt()
                : "model=" + candidate.mappingModel();
        if (variants.size() >= 256) return;
        JsonObject copy = geometry.deepCopy();
        // A projectile has no item slot: the model must be bound to the native
        // projectile actor, not the player's hand. Retain original cube pivots.
        for (JsonElement element : copy.getAsJsonArray("minecraft:geometry")) {
            for (JsonElement bone : element.getAsJsonObject().getAsJsonArray("bones")) {
                bone.getAsJsonObject().remove("binding");
            }
        }
        variants.putIfAbsent(selector, new Variant(selector, safe, copy, texture));
    }

    void write(BedrockReference reference, Map<String, byte[]> files, List<String> notices) {
        if (variants.isEmpty()) return;
        try {
            byte[] source = reference.read(ENTITY).orElse(null);
            if (source == null) {
                notices.add("custom trident projectiles: native client reference unavailable; vanilla projectile retained");
                return;
            }
            JsonObject entity = JsonParser.parseString(new String(source, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, byte[]> output = compile(entity);
            files.putAll(output);
            notices.add("custom trident projectile variants: " + variants.size());
        } catch (IOException | RuntimeException failure) {
            notices.add("custom trident projectiles unavailable: " + failure.getMessage());
        }
    }

    Map<String, byte[]> compile(JsonObject entity) throws IOException {
        JsonObject description = entity.getAsJsonObject("minecraft:client_entity").getAsJsonObject("description");
        if (!"minecraft:thrown_trident".equals(description.get("identifier").getAsString()))
            throw new IOException("Unexpected native trident identifier");
        JsonObject geometries = description.getAsJsonObject("geometry");
        JsonObject textures = description.getAsJsonObject("textures");
        if (!geometries.has("default") || !textures.has("default")) throw new IOException("Native trident default missing");
        // The native sample has no explicit render controller. Do not silently
        // replace an unfamiliar future multi-controller implementation.
        if (description.has("render_controllers") && !description.getAsJsonArray("render_controllers").isEmpty())
            throw new IOException("Native trident has an unfamiliar render controller");
        JsonObject materials = description.has("materials") ? description.getAsJsonObject("materials") : new JsonObject();
        if (!materials.has("default")) materials.addProperty("default", "entity_alphatest");
        description.add("materials", materials);
        Map<String, byte[]> result = new LinkedHashMap<>();
        JsonArray geometryArray = new JsonArray(), textureArray = new JsonArray();
        geometryArray.add("Geometry.default"); textureArray.add("Texture.default");
        JsonObject selectors = new JsonObject();
        int index = 0;
        for (Variant v : variants.values()) {
            String key = "twilight_" + (++index);
            String geometryId = v.geometry().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                    .getAsJsonObject("description").get("identifier").getAsString();
            String texturePath = "textures/twilight/" + v.safe() + "_flight";
            geometries.addProperty(key, geometryId);
            textures.addProperty(key, texturePath);
            geometryArray.add("Geometry." + key); textureArray.add("Texture." + key);
            result.put("models/entity/geometry." + v.safe() + "_flight.geo.json", BedrockPackCompiler.jsonBytes(v.geometry()));
            result.put(texturePath + ".png", v.texture());
            selectors.addProperty(v.selector(), index);
        }
        JsonObject arrays = new JsonObject(), geo = new JsonObject(), tex = new JsonObject();
        geo.add("Array.trident_geometry", geometryArray); tex.add("Array.trident_texture", textureArray);
        arrays.add("geometries", geo); arrays.add("textures", tex);
        String selected = "math.clamp(q.property('" + PROPERTY + "'), 0, " + index + ")";
        JsonObject controller = new JsonObject(); controller.add("arrays", arrays);
        controller.addProperty("geometry", "Array.trident_geometry[" + selected + "]");
        JsonArray mats = new JsonArray(); JsonObject mat = new JsonObject();
        mat.addProperty("*", "Material.default"); mats.add(mat); controller.add("materials", mats);
        JsonArray texRef = new JsonArray(); texRef.add("Array.trident_texture[" + selected + "]"); controller.add("textures", texRef);
        JsonObject controllers = new JsonObject(); controllers.add(CONTROLLER, controller);
        JsonObject root = new JsonObject(); root.addProperty("format_version", "1.8.0"); root.add("render_controllers", controllers);
        JsonArray refs = new JsonArray(); refs.add(CONTROLLER); description.add("render_controllers", refs);
        JsonObject catalog = new JsonObject(); catalog.addProperty("format", 1); catalog.add("selectors", selectors);
        result.put(ENTITY, BedrockPackCompiler.jsonBytes(entity));
        result.put("render_controllers/twilight_trident_projectile.json", BedrockPackCompiler.jsonBytes(root));
        result.put(CATALOG, BedrockPackCompiler.jsonBytes(catalog));
        return result;
    }
}
