/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import com.siberanka.twilight.world.BiomeMatcher;
import com.siberanka.twilight.world.BiomeSlots;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Client-native ambient loops and mood sounds for the actual Bedrock biome slots. */
final class BiomeAmbience {
    private BiomeAmbience() {}
    static void compile(Map<String, Map<String, ?>> biomes, BiomeSlots slots,
                        Map<String, byte[]> files, List<String> notices) {
        JsonObject definitions = object(read(files.get("sounds/sound_definitions.json")), "sound_definitions");
        JsonObject sounds = read(files.get("sounds.json"));
        JsonObject named = object(sounds, "individual_named_sounds");
        JsonObject events = object(named, "events");
        int count = 0;
        for (BiomeSlots.Slot slot : slots.slots()) {
            JsonObject selected = null;
            for (String key : slot.biomes()) {
                Map<String, ?> biome = biomes.get(key);
                if (biome == null) continue;
                JsonObject ambience = convert(biome, definitions, events);
                if (ambience.size() == 0) continue;
                if (selected == null) selected = ambience;
                else if (!selected.equals(ambience)) notices.add("biome ambience shares a Bedrock slot: " + key);
            }
            if (selected == null) continue;
            String path = "biomes/" + slot.name() + ".client_biome.json";
            JsonObject root = read(files.get(path));
            object(object(root, "minecraft:client_biome"), "components").add("minecraft:ambient_sounds", selected);
            files.put(path, BedrockPackCompiler.jsonBytes(root));
            count++;
        }
        if (count > 0) {
            files.put("sounds.json", BedrockPackCompiler.jsonBytes(sounds));
            notices.add("native biome ambience: " + count + " Bedrock slots");
        }
    }

    static JsonObject convert(Map<String, ?> biome, JsonObject definitions, JsonObject events) {
        Map<?, ?> attributes = map(biome.get("attributes"));
        Map<?, ?> ambient = map(BiomeMatcher.attribute(attributes, "audio/ambient_sounds"));
        Map<?, ?> effects = map(biome.get("effects"));
        JsonObject result = new JsonObject();
        for (String kind : List.of("loop", "mood", "addition")) {
            Object value = ambient.get(kind.equals("addition") ? "additions" : kind);
            if (value == null) value = effects.get(switch (kind) {
                case "loop" -> "ambient_sound";
                case "mood" -> "mood_sound";
                default -> "additions_sound";
            });
            String sound = soundId(value);
            if (sound == null) continue;
            String id = sound.contains(":") ? sound : "minecraft:" + sound;
            String alias;
            if (definitions.has(id)) {
                alias = id.replace(':', '.');
                JsonObject event = new JsonObject();
                event.addProperty("sound", id);
                events.add(alias, event);
            } else if (id.startsWith("minecraft:")) {
                alias = id.substring(10).replace("soul_sand_valley", "soulsand_valley");
                // Only native ambient event names; unknown Java sounds keep Bedrock's default.
                if (!alias.matches("ambient\\.(cave|((nether_wastes|soulsand_valley|crimson_forest|warped_forest|basalt_deltas)\\.(loop|mood|additions))|underwater\\.loop(\\.additions(\\.(rare|ultra_rare))?)?)")) continue;
            } else continue;
            if (kind.equals("addition")) {
                Object chance = map(value).get("tick_chance");
                if (!(chance instanceof Number number) || !Double.isFinite(number.doubleValue())) continue;
                JsonObject addition = new JsonObject();
                addition.addProperty("asset", alias);
                addition.addProperty("chance", Math.clamp(number.doubleValue(), 0, 1));
                result.add(kind, addition);
            } else result.addProperty(kind, alias);
        }
        return result;
    }
    private static String soundId(Object value) {
        if (value instanceof String s) return s;
        Map<?, ?> map = map(value);
        Object sound = map.get("sound_id");
        if (sound == null) sound = map.get("sound");
        return sound instanceof String s ? s : sound instanceof Map<?, ?> ? soundId(sound) : null;
    }
    private static Map<?, ?> map(Object value) { return value instanceof Map<?, ?> map ? map : Map.of(); }
    private static JsonObject read(byte[] bytes) {
        return bytes == null ? new JsonObject() : JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
    }
    private static JsonObject object(JsonObject parent, String key) {
        if (!parent.has(key)) parent.add(key, new JsonObject());
        return parent.getAsJsonObject(key);
    }
}
