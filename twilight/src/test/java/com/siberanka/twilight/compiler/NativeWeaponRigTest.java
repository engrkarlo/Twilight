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
        assertTrue(attach.toString().contains("q.item_in_use_duration"));
        assertTrue(attach.toString().contains("c.owning_entity->v.item_use_normalized"));
        assertTrue(attach.toString().contains("q.main_hand_item_use_duration"));
        assertTrue(attach.toString().contains("q.delta_time"));
        assertTrue(attach.toString().contains("c.owning_entity->v.attack_time"));
        assertTrue(attach.toString().contains("v.twilight_spear_aim <= 0.0001"));
        assertFalse(attach.toString().contains("q.kinetic_weapon_"),"1.21.130 queries cannot be used in a 1.21.0 attachable");
        assertEquals("1.21.0",attach.get("format_version").getAsString());
        assertTrue(attach.toString().contains("v.twilight_spear_time = 0.0;"));
        assertTrue(attach.toString().contains("v.twilight_spear_damage + 0.4"));
        assertTrue(attach.toString().contains("v.twilight_spear_recover"));
        assertTrue(attach.toString().contains("v.twilight_spear_using ? 0.0"));
    }
    @Test void materialStagesRemainOrderedAndUseNativeSignals() {
        for(String material:java.util.List.of("wooden","stone","copper","iron","golden","diamond","netherite")) {
            var timing=NativeWeaponRig.spearTiming("minecraft:"+material+"_spear");
            assertTrue(timing.start()>0);
            assertTrue(timing.roll()>timing.start());
            assertTrue(timing.lower()>timing.roll());
            assertTrue(timing.recover()>timing.lower());
            var attach=BedrockPackCompiler.attachable("twilight:test","test","textures/test",false,null);
            var poses=JsonParser.parseString("{\"animations\":{}}").getAsJsonObject();
            NativeWeaponRig.authoredSpear(attach,poses,"test","minecraft:"+material+"_spear");
            String scripts=attach.getAsJsonObject("minecraft:attachable").getAsJsonObject("description").getAsJsonObject("scripts").toString();
            assertTrue(scripts.contains("v.twilight_spear_delay = "+timing.start()+";"));
            assertTrue(scripts.contains("v.twilight_spear_damage = "+timing.recover()+";"));
            assertTrue(scripts.contains("v.twilight_spear_using ? math.min("));
            assertFalse(NativeWeaponRig.spearArmWeight(timing).contains("kinetic_weapon"));
            assertTrue(NativeWeaponRig.spearArmWeight(timing).contains("variable.item_use_normalized"));
        }
        assertEquals(.4,NativeWeaponRig.spearTiming("minecraft:netherite_spear").start(),1e-9);
        assertEquals(10.5,NativeWeaponRig.spearTiming("minecraft:diamond_spear").recover(),1e-9);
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
