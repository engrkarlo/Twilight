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
        assertEquals(3,catalog.get("format").getAsInt());
        assertEquals(1,catalog.getAsJsonObject("selectors").get("model=demo:sandstorm").getAsInt());
        assertFalse(files.containsKey("entity/thrown_trident.entity.json"),"vanilla renderer must remain unchanged");
        var flight=JsonParser.parseString(new String(files.get("animations/twilight_trident_projectile.animation.json"),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertTrue(flight.toString().contains("v.twilight_yaw"));
        assertTrue(flight.toString().contains("v.twilight_pitch"));
        JsonObject result=JsonParser.parseString(new String(files.get("entity/trident_projectile_1.entity.json"),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject()
                .getAsJsonObject("minecraft:client_entity").getAsJsonObject("description");
        assertEquals("twilight:trident_projectile_1",result.get("identifier").getAsString());
        String scripts=result.getAsJsonObject("scripts").toString();
        assertTrue(scripts.contains("query.property('twilight:flight_yaw') - query.body_y_rotation"));
        assertTrue(scripts.contains("90.0 - query.property('twilight:flight_elevation')"));
        assertFalse(scripts.contains("query.position("));
        assertFalse(scripts.contains("query.target_y_rotation"));
        assertTrue(scripts.contains("twilight_tip_offset"));
        assertEquals(1,result.getAsJsonObject("scripts").getAsJsonArray("pre_animation").size(), "temporary variables stay within one Molang expression");
        assertEquals("geometry.twilight.test_flight",result.getAsJsonObject("geometry").get("default").getAsString());
        assertFalse(JsonParser.parseString(new String(files.get("models/entity/geometry.test_flight.geo.json"), java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                .getAsJsonArray("bones").get(0).getAsJsonObject().has("binding"));
    }
    @Test void headDirectionUsesBedrockModelAndAnimationAxes() {
        // At actor yaw 0, model -Z is world +Z and model +X is
        // world -X. Bedrock negates animation rotation on X and Y.
        for(double body:new double[]{0,45,90,180,-90})
            for(double[] v:List.of(new double[]{0,0,1},new double[]{0,0,-1},new double[]{1,0,0},
                    new double[]{-1,0,0},new double[]{0,-1,0},new double[]{0,1,0},
                    new double[]{1,-2,3},new double[]{-3,2,-1})) {
                double h=Math.hypot(v[0],v[2]),len=Math.hypot(h,v[1]);
                double yaw=-Math.toDegrees(Math.atan2(v[0],v[2]));
                double elevation=Math.toDegrees(Math.atan2(v[1],h));
                double pitch=Math.toRadians(90-elevation),localYaw=Math.toRadians(yaw-body);
                double modelX=Math.sin(localYaw)*Math.sin(pitch);
                double modelY=Math.cos(pitch);
                double modelZ=-Math.cos(localYaw)*Math.sin(pitch);
                double a=Math.toRadians(body);
                double worldX=-Math.cos(a)*modelX+Math.sin(a)*modelZ;
                double worldZ=-Math.sin(a)*modelX-Math.cos(a)*modelZ;
                assertEquals(v[0]/len,worldX,1e-9);
                assertEquals(v[1]/len,modelY,1e-9);
                assertEquals(v[2]/len,worldZ,1e-9);
            }
    }
    @Test void modernRotationAndChargeInterpolation() {
        JsonObject rotation = JsonParser.parseString("{\"x\":-90,\"y\":45,\"z\":-90}").getAsJsonObject();
        assertTrue(BedrockPackCompiler.modernElementRotation(rotation));
        assertArrayEquals(new double[]{-90,45,-90},BedrockPackCompiler.modernAngles(rotation));
        assertTrue(BedrockPackCompiler.chargeVector(new double[]{170,0,0},new double[]{-170,0,0},true,false)
                .get(0).getAsString().contains("(20.0)"));
    }
}
