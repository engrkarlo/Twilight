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
    @Test void spearUsesNativeHeldAndHitControllers() {
        assertTrue(NativeWeaponRig.spear("minecraft:netherite_spear"));
        assertFalse(NativeWeaponRig.spear("minecraft:trident"));
        var d = NativeWeaponRig.spear("twilight:test","textures/test").getAsJsonObject("minecraft:attachable").getAsJsonObject("description");
        assertEquals("geometry.spear",d.getAsJsonObject("geometry").get("default").getAsString());
        assertEquals("controller.animation.spear.hit",d.getAsJsonObject("animations").get("hit_controller").getAsString());
    }
}
