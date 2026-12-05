package com.siberanka.twilight.compiler;
import com.google.gson.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class TridentProjectilesTest {
    @Test void usesDeterministicSelectorsAndRetainsNativeFallback() throws Exception {
        var compiler = new TridentProjectiles();
        JsonObject geometry = JsonParser.parseString("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.twilight.test_flight"},
                "bones":[{"name":"bone","binding":"q.item_slot_to_bone_name(context.item_slot)","pivot":[0,8,0]}]}]}
                """).getAsJsonObject();
        compiler.add(new ItemCandidate("minecraft:trident","demo:sandstorm",OptionalInt.empty(),"test"),
                "test", geometry, new byte[]{1,2});
        JsonObject nativeEntity = JsonParser.parseString("""
                {"minecraft:client_entity":{"description":{"identifier":"minecraft:thrown_trident",
                "geometry":{"default":"geometry.trident"},"textures":{"default":"textures/entity/trident",
                "loyalty_rope":"textures/entity/loyalty_rope"}}}}
                """).getAsJsonObject();
        var files = compiler.compile(nativeEntity);
        JsonObject catalog = JsonParser.parseString(new String(files.get(TridentProjectiles.CATALOG), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(1,catalog.getAsJsonObject("selectors").get("model=demo:sandstorm").getAsInt());
        JsonObject result = JsonParser.parseString(new String(files.get("entity/thrown_trident.entity.json"), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject()
                .getAsJsonObject("minecraft:client_entity").getAsJsonObject("description");
        assertEquals("geometry.trident",result.getAsJsonObject("geometry").get("default").getAsString());
        assertTrue(result.getAsJsonObject("textures").has("loyalty_rope"));
        assertFalse(JsonParser.parseString(new String(files.get("models/entity/geometry.test_flight.geo.json"), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                .getAsJsonArray("bones").get(0).getAsJsonObject().has("binding"));
    }
    @Test void modernRotationAndChargeInterpolation() {
        JsonObject rotation = JsonParser.parseString("{\"x\":-90,\"y\":45,\"z\":-90}").getAsJsonObject();
        assertTrue(BedrockPackCompiler.modernElementRotation(rotation));
        assertArrayEquals(new double[]{-90,45,-90},BedrockPackCompiler.modernAngles(rotation));
        assertTrue(BedrockPackCompiler.chargeVector(new double[]{170,0,0},new double[]{-170,0,0},true,false)
                .get(0).getAsString().contains("(20.0)"));
    }
}
