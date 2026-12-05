package com.siberanka.twilight.compiler;
import com.google.gson.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class NativeWeaponRigTest {
    @Test void tridentUsesNativePoleAndController() {
        JsonObject geometry = JsonParser.parseString("""
            {"minecraft:geometry":[{"bones":[{"name":"bone","pivot":[0,8,0],"cubes":[{"size":[1,31,1]}]}]}]}
            """).getAsJsonObject();
        NativeWeaponRig.tridentGeometry(geometry);
        var bone = geometry.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones").get(0).getAsJsonObject();
        assertEquals("pole",bone.get("name").getAsString());
        assertEquals(24,bone.getAsJsonArray("pivot").get(1).getAsInt());
        var d = NativeWeaponRig.trident("twilight:test","geometry.test","textures/test").getAsJsonObject("minecraft:attachable").getAsJsonObject("description");
        assertEquals("controller.animation.trident.wield",d.getAsJsonObject("animations").get("wield").getAsString());
        assertTrue(d.getAsJsonObject("animations").has("wield_first_person_riptide"));
    }
    @Test void preservesNativeWeaponCategoriesWithoutInventingBowTags() {
        assertEquals(java.util.List.of("minecraft:is_spear"),NativeWeaponRig.nativeTags("minecraft:netherite_spear"));
        assertEquals(java.util.List.of("minecraft:is_trident"),NativeWeaponRig.nativeTags("minecraft:trident"));
        assertEquals(java.util.List.of("minecraft:is_sword","minecraft:is_tool"),NativeWeaponRig.nativeTags("minecraft:mace"));
        assertEquals(java.util.List.of("minecraft:is_sword","minecraft:is_tool"),NativeWeaponRig.nativeTags("minecraft:iron_sword"));
        assertTrue(NativeWeaponRig.nativeTags("minecraft:bow").isEmpty());
        assertTrue(NativeWeaponRig.nativeTags("minecraft:crossbow").isEmpty());
        assertTrue(NativeWeaponRig.nativeTags("minecraft:paper").isEmpty());
    }
    @Test void authoredSpearDoesNotApplyTextureMeshIdleOffsets() {
        JsonObject geometry=JsonParser.parseString("""
            {"minecraft:geometry":[{"bones":[{"name":"bone","binding":"q.item_slot_to_bone_name(c.item_slot)","pivot":[0,8,0],"cubes":[]}]}]}
            """).getAsJsonObject();
        NativeWeaponRig.spearGeometry(geometry);
        JsonArray bones=geometry.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
        assertEquals("spear",bones.get(0).getAsJsonObject().get("name").getAsString());
        assertTrue(bones.get(0).getAsJsonObject().has("binding"));
        assertEquals("spear",bones.get(1).getAsJsonObject().get("parent").getAsString());
        assertFalse(bones.get(1).getAsJsonObject().has("binding"));
        assertEquals(8,bones.get(0).getAsJsonObject().getAsJsonArray("pivot").get(1).getAsInt());
        JsonObject attach=BedrockPackCompiler.attachable("twilight:test","test","textures/test",false,null);
        JsonObject poses=JsonParser.parseString("{\"animations\":{}}").getAsJsonObject();
        NativeWeaponRig.authoredSpear(attach,poses,"test");
        assertTrue(attach.toString().contains("third_person_right"));
        assertFalse(attach.toString().contains("controller.animation.spear.held"));
        assertTrue(attach.toString().contains("held_third_person"));
        assertTrue(poses.toString().contains("spear_hit_sound"));
        assertFalse(poses.toString().contains("-27.0"));
        assertTrue(attach.toString().contains("c.owning_entity->q.item_in_use_duration"));
        assertTrue(attach.toString().contains("c.owning_entity->v.attack_time"));
        assertTrue(attach.toString().contains("v.twilight_spear_aim <= 0.0001"));
        for(String phase:java.util.List.of("delay","dismount_duration","knockback_duration","damage_duration"))
            assertTrue(attach.toString().contains("q.kinetic_weapon_"+phase));
        assertTrue(attach.toString().contains("v.twilight_spear_recover"));
        assertTrue(attach.toString().contains("v.twilight_spear_using ? 0.0"));
    }
    @Test void authoredActionUsesSeparateGripAndThrustPoses() {
        JsonObject display=JsonParser.parseString("""
            {"firstperson_righthand":{"rotation":[20,30,40],"translation":[2,3,4],"scale":[1,1,1]},
             "thirdperson_righthand":{"rotation":[0,0,30]}}
            """).getAsJsonObject();
        var model=new ResolvedJavaModel("demo:spear",new JsonArray(),java.util.Map.of(),display,true,false);
        var normal=BedrockPackCompiler.animations("test",model,false,null).getAsJsonObject("animations");
        var posed=BedrockPackCompiler.authoredSpearPoses("test",model).getAsJsonObject("animations");
        assertEquals(normal.get("animation.twilight.test.first_person_right"),posed.get("animation.twilight.test.first_person_right"));
        assertEquals(normal.get("animation.twilight.test.first_person_left"),posed.get("animation.twilight.test.first_person_left"));
        for(String view:java.util.List.of("first","third")) {
            var motion=posed.getAsJsonObject("animation.twilight.test.spear_"+view+"_delta").getAsJsonObject("bones").getAsJsonObject("bone");
            assertTrue(motion.get("position").toString().contains("v.twilight_spear_jab"));
            assertTrue(motion.get("rotation").toString().contains("v.twilight_spear_aim"));
            assertTrue(motion.get("rotation").toString().contains("v.twilight_spear_roll"));
            assertTrue(motion.get("rotation").toString().contains("v.twilight_spear_lower"));
        }
    }
    @Test void spearUsesNativeHeldAndHitControllers() {
        assertTrue(NativeWeaponRig.spear("minecraft:netherite_spear"));
        assertFalse(NativeWeaponRig.spear("minecraft:trident"));
        var d = NativeWeaponRig.spear("twilight:test","textures/test").getAsJsonObject("minecraft:attachable").getAsJsonObject("description");
        assertEquals("geometry.spear",d.getAsJsonObject("geometry").get("default").getAsString());
        assertEquals("controller.animation.spear.hit",d.getAsJsonObject("animations").get("hit_controller").getAsString());
    }
}
