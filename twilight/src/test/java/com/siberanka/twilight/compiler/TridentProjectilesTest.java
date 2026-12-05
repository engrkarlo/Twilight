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
        var files=compiler.compile();
        JsonObject catalog=JsonParser.parseString(new String(files.get(TridentProjectiles.CATALOG),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(2,catalog.get("format").getAsInt());
        assertEquals(1,catalog.getAsJsonObject("selectors").get("model=demo:sandstorm").getAsInt());
        assertFalse(files.containsKey("entity/thrown_trident.entity.json"),"vanilla renderer must remain unchanged");
        var flight=JsonParser.parseString(new String(files.get("animations/twilight_trident_projectile.animation.json"),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertTrue(flight.toString().contains("v.twilight_yaw"));
        assertTrue(flight.toString().contains("v.twilight_pitch"));
        JsonObject result=JsonParser.parseString(new String(files.get("entity/trident_projectile_1.entity.json"),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject()
                .getAsJsonObject("minecraft:client_entity").getAsJsonObject("description");
        assertEquals("twilight:trident_projectile_1",result.get("identifier").getAsString());
        assertTrue(result.getAsJsonObject("scripts").toString().contains("math.atan2(t.dx, t.dz)"));
        assertTrue(result.getAsJsonObject("scripts").toString().contains(": v.twilight_world_yaw"));
        assertTrue(result.getAsJsonObject("scripts").toString().contains("v.twilight_yaw = v.twilight_world_yaw - query.body_y_rotation"));
        assertTrue(result.getAsJsonObject("scripts").toString().contains("-90.0 - math.atan2(t.dy,t.h)"));
        assertTrue(result.getAsJsonObject("scripts").toString().contains("t.speed >= v.twilight_speed * 0.25"));
        assertTrue(result.getAsJsonObject("scripts").toString().contains(": v.twilight_pitch"));
        assertEquals(1,result.getAsJsonObject("scripts").getAsJsonArray("pre_animation").size(), "temporary variables stay within one Molang expression");
        assertEquals("geometry.twilight.test_flight",result.getAsJsonObject("geometry").get("default").getAsString());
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
