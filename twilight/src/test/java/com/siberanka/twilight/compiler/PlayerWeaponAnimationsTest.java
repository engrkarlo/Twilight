package com.siberanka.twilight.compiler;
import java.util.*;
import com.google.gson.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PlayerWeaponAnimationsTest {
    @Test void rewritesVanillaIdentityWithoutChangingOtherNames() {
        var types=Map.of("shield",Set.of("twilight:shield_x"),"bow",Set.of("twilight:bow_x"));
        String expr=PlayerWeaponAnimations.rewrite("query.get_equipped_item_name('off_hand') != 'shield' && query.get_equipped_item_name == 'bow'",types);
        assertTrue(expr.contains("!(query.get_equipped_item_name('off_hand') == 'shield' ||"));
        assertTrue(expr.contains("'slot.weapon.offhand', 'twilight:shield_x'"));
        assertTrue(expr.contains("'slot.weapon.mainhand', 'twilight:bow_x'"));
        assertEquals("query.get_equipped_item_name == 'filled_map'",PlayerWeaponAnimations.rewrite("query.get_equipped_item_name == 'filled_map'",types));
    }
    @Test void customCrossbowsNeverEnterVanillaStateMachine() {
        var types=Map.of("crossbow",Set.of("twilight:crossbow_x"));
        String exit="query.get_equipped_item_name != 'crossbow' || (query.item_remaining_use_duration <= 0.0 && !query.item_is_charged)";
        assertEquals(exit,PlayerWeaponAnimations.rewrite(exit,types));
        JsonObject root=JsonParser.parseString("""
            {"animation_controllers":{"controller.animation.player.root":{"states":{
              "first_person":{"animations":[{"first_person_crossbow_equipped":"query.get_equipped_item_name == 'crossbow'"}]},
              "third_person":{"animations":[{"crossbow_controller":"query.get_equipped_item_name == 'crossbow'"}]}}}}}
            """).getAsJsonObject();
        PlayerWeaponAnimations.patch(root,types,Set.of());
        String out=root.toString();
        assertTrue(out.contains("query.is_using_item"));
        assertTrue(out.contains("!query.item_is_charged"));
        assertTrue(out.contains("twilight:crossbow_x"));
        assertTrue(out.contains("crossbow_hold"));
        assertTrue(out.contains("\"crossbow_controller\":\"query.get_equipped_item_name == 'crossbow'\""));
    }
    @Test void firstPersonLeftArmUsesDedicatedTagAndReflectsNativePose() {
        JsonObject root=JsonParser.parseString("""
            {"animations":{
              "animation.player.first_person.empty_hand":{"bones":{"rightarm":{"position":[13.5,-10,12],"rotation":[95,-45,115]}}},
              "animation.player.first_person.swap_item":{"bones":{"leftarm":{"position":[0,-10,0]}}},
              "animation.player.first_person.shield_block":{"bones":{"leftarm":{"position":[0,-10,0]},"rightarm":{"position":[0,-10,0]}}}
            }}
            """).getAsJsonObject();
        PlayerWeaponAnimations.patchFirstPerson(root);
        var bones=root.getAsJsonObject("animations").getAsJsonObject("animation.player.first_person.empty_hand").getAsJsonObject("bones");
        assertTrue(bones.getAsJsonObject("leftarm").toString().contains("twilight:visible_offhand"));
        assertTrue(bones.getAsJsonObject("leftarm").getAsJsonArray("position").get(0).getAsString().contains("-(13.5)"));
        assertEquals(13.5,bones.getAsJsonObject("rightarm").getAsJsonArray("position").get(0).getAsDouble());
    }
    @Test void customOffhandHidesOnlyArmMeshNotTheAttachmentPose() {
        JsonObject root=JsonParser.parseString("""
            {"render_controllers":{"controller.render.player.first_person":{"part_visibility":[
              {"rightArm":"native_right"},{"leftArm":"native_left"},{"leftSleeve":"native_sleeve"}]},
              "controller.render.player.third_person":{"part_visibility":[{"leftArm":true}]}}}
            """).getAsJsonObject();
        PlayerWeaponAnimations.patchRender(root);
        var parts=root.getAsJsonObject("render_controllers").getAsJsonObject("controller.render.player.first_person").getAsJsonArray("part_visibility");
        assertEquals("native_right",parts.get(0).getAsJsonObject().get("rightArm").getAsString());
        assertTrue(parts.get(1).getAsJsonObject().get("leftArm").getAsString().contains("(native_left) && !("));
        assertTrue(parts.get(2).getAsJsonObject().get("leftSleeve").getAsString().contains("twilight:visible_offhand"));
        assertTrue(root.getAsJsonObject("render_controllers").getAsJsonObject("controller.render.player.third_person")
                .getAsJsonArray("part_visibility").get(0).getAsJsonObject().get("leftArm").getAsBoolean());
    }
    @Test void authoredSpearsRemoveStaticMainGripButKeepNativeMotion() {
        JsonObject root=new JsonObject(), definitions=new JsonObject();root.add("animations",definitions);
        for(String phase:List.of("hold","use","attack")) {
            definitions.add("animation.player.first_person.melee_spear_"+phase,JsonParser.parseString("""
                {"bones":{"rightitem":{"position":["-1.5 + v.motion",2,3.5],"rotation":[45,"55 + v.turn",-12.5]},"leftitem":{"position":[1,2,3]}}}
                """));
            definitions.add("animation.humanoid.melee_spear_"+phase,JsonParser.parseString("""
                {"bones":{"rightitem":{"position":[0,-1.5,-1.5],"rotation":["v.jab",0,0]},"rightarm":{"rotation":[1,2,3]}}}
                """));
        }
        definitions.add("animation.player.melee_spear_attack",definitions.get("animation.humanoid.melee_spear_attack").deepCopy());
        String custom=PlayerWeaponAnimations.any("mainhand",Set.of("twilight:spear_x"));
        PlayerWeaponAnimations.patchFirstPersonSpears(root,custom);
        PlayerWeaponAnimations.patchThirdPersonSpears(root,custom);
        PlayerWeaponAnimations.patchThirdPersonSpearAttack(root,custom);
        var first=definitions.getAsJsonObject("animation.player.first_person.melee_spear_use").getAsJsonObject("bones");
        assertTrue(first.getAsJsonObject("rightitem").toString().contains("v.motion"));
        assertTrue(first.getAsJsonObject("rightitem").toString().contains("v.turn"));
        assertTrue(first.getAsJsonObject("rightitem").toString().contains("twilight:spear_x"));
        assertEquals(1,first.getAsJsonObject("leftitem").getAsJsonArray("position").get(0).getAsInt());
        for(String name:List.of("animation.humanoid.melee_spear_hold","animation.humanoid.melee_spear_use","animation.player.melee_spear_attack")) {
            var bones=definitions.getAsJsonObject(name).getAsJsonObject("bones");
            assertTrue(bones.getAsJsonObject("rightitem").get("position").toString().contains("twilight:spear_x"));
            assertEquals("v.jab",bones.getAsJsonObject("rightitem").getAsJsonArray("rotation").get(0).getAsString());
            assertEquals(1,bones.getAsJsonObject("rightarm").getAsJsonArray("rotation").get(0).getAsInt());
        }
    }
    @Test void customShieldSuppressesOnlyNativeItemOffsets() {
        JsonObject root=JsonParser.parseString("""
            {"animations":{
              "animation.player.shield_block_main_hand":{"bones":{"rightarm":{"rotation":[-20,-30,-25]},"rightitem":{"position":[-1,-3,0],"rotation":[0,-60,-45]}}},
              "animation.player.shield_block_off_hand":{"bones":{"leftarm":{"rotation":[-20,20,20]},"leftitem":{"position":[1,-3,0],"rotation":[0,70,65]}}}
            }}
            """).getAsJsonObject();
        PlayerWeaponAnimations.patchThirdPersonShields(root);
        var bones=root.getAsJsonObject("animations").getAsJsonObject("animation.player.shield_block_off_hand").getAsJsonObject("bones");
        assertTrue(bones.getAsJsonObject("leftitem").toString().contains("twilight:shield"));
        assertEquals(20,bones.getAsJsonObject("leftarm").getAsJsonArray("rotation").get(1).getAsInt());
    }
    @Test void ordinaryOffhandItemsNeverReceiveMapPose() {
        JsonObject root=JsonParser.parseString("""
            {"animation_controllers":{"controller.animation.player.root":{"states":{
             "first_person":{"animations":[]},
             "third_person":{"animations":[{"brandish_spear":"variable.is_brandishing_spear"},
             {"use_item_progress":"variable.use_item_startup_progress > 0"}]}}}}}
            """).getAsJsonObject();
        PlayerWeaponAnimations.patch(root,Map.of("trident",Set.of("twilight:trident_x")),Set.of("twilight:ordinary_x"));
        String out=root.toString();
        assertFalse(out.contains("first_person_map_hold_off_hand"));
        assertFalse(out.contains("twilight:ordinary_x"));
        assertTrue(out.contains("twilight:trident_x"));
        assertFalse(out.contains("twilight:wings_x"));
    }
}
