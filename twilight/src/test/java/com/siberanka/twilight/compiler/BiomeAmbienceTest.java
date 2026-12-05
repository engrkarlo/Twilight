package com.siberanka.twilight.compiler;
import com.google.gson.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class BiomeAmbienceTest {
    @Test void convertsModernAmbientAttributes() {
        JsonObject definitions = new JsonObject(), events = new JsonObject();
        definitions.add("demo:ambient.loop", new JsonObject());
        Map<String, ?> biome = Map.of("attributes", Map.of("audio/ambient_sounds", Map.of(
            "loop", Map.of("sound_id", "demo:ambient.loop"),
            "mood", Map.of("sound", "ambient.soul_sand_valley.mood"),
            "additions", Map.of("sound", "ambient.underwater.loop.additions.rare", "tick_chance", 0.00055))));
        JsonObject result = BiomeAmbience.convert(biome, definitions, events);
        assertEquals("demo.ambient.loop", result.get("loop").getAsString());
        assertEquals("demo:ambient.loop", events.getAsJsonObject("demo.ambient.loop").get("sound").getAsString());
        assertEquals("ambient.soulsand_valley.mood", result.get("mood").getAsString());
        assertEquals(0.00055, result.getAsJsonObject("addition").get("chance").getAsDouble());
    }
}
