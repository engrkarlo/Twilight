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
    @Test void onlyVisibleOffhandItemsReceiveFirstPersonPose() {
        JsonObject root=JsonParser.parseString("""
            {"animation_controllers":{"controller.animation.player.root":{"states":{
             "first_person":{"animations":[]},
             "third_person":{"animations":[{"brandish_spear":"variable.is_brandishing_spear"},
             {"use_item_progress":"variable.use_item_startup_progress > 0"}]}}}}}
            """).getAsJsonObject();
        PlayerWeaponAnimations.patch(root,Map.of("trident",Set.of("twilight:trident_x")),Set.of("twilight:ordinary_x"));
        String out=root.toString();
        assertTrue(out.contains("first_person_map_hold_off_hand"));
        assertTrue(out.contains("twilight:ordinary_x"));
        assertTrue(out.contains("twilight:trident_x"));
        assertFalse(out.contains("twilight:wings_x"));
    }
}
