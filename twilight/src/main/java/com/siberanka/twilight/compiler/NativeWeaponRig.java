/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import java.util.*;

/** Use the vanilla client weapon animation contracts instead of applying a generic item pose over them. */
final class NativeWeaponRig {
    private NativeWeaponRig() {}
    static boolean spear(String base) {
        return base.startsWith("minecraft:") && base.endsWith("_spear");
    }
    /** Native categories checked against Geyser b1318's Bedrock item tag table.
     * Do not invent bow/crossbow tags or change their charge-on-draw behavior. */
    static List<String> nativeTags(String base) {
        if (spear(base)) return List.of("minecraft:is_spear");
        if (base.equals("minecraft:trident")) return List.of("minecraft:is_trident");
        if (base.equals("minecraft:mace")) return List.of("minecraft:is_sword", "minecraft:is_tool");
        if (!base.matches("minecraft:(wooden|stone|copper|iron|golden|diamond|netherite)_(sword|axe|pickaxe|shovel|hoe)"))
            return List.of();
        return List.of("minecraft:is_" + base.substring(base.lastIndexOf('_') + 1), "minecraft:is_tool");
    }
    static boolean tridentCompatible(List<ResolvedJavaModel> states) {
        if (states.size() < 2) return false;
        var first = states.getFirst();
        return first.isThreeDimensional() && first.parts().isEmpty()
                && states.stream().allMatch(s -> s.parts().isEmpty() && Objects.equals(first.elements(), s.elements())
                && Objects.equals(first.textures(), s.textures()));
    }
    static void tridentGeometry(JsonObject geometry) {
        JsonObject bone = geometry.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                .getAsJsonArray("bones").get(0).getAsJsonObject();
        // Vanilla pole pivot is 24, not the generic item pivot of 8.
        // Java's authored model coordinates are retained, including cube pivots.
        bone.addProperty("name", "pole");
        bone.add("pivot", BedrockPackCompiler.numberArray(0, 24, 0));
    }
    static JsonObject trident(String identifier, String geometry, String texture) {
        JsonObject root = base(identifier, geometry, texture);
        JsonObject description = desc(root), animations = new JsonObject();
        animations.addProperty("wield", "controller.animation.trident.wield");
        for (String animation : List.of("wield_first_person", "wield_first_person_raise",
                "wield_first_person_raise_shake", "wield_first_person_riptide",
                "wield_third_person", "wield_third_person_raise"))
            animations.addProperty(animation, "animation.trident." + animation);
        description.add("animations", animations);
        JsonObject scripts = new JsonObject();
        JsonArray pre = new JsonArray();
        pre.add("variable.charge_amount = math.clamp((query.main_hand_item_max_duration - (query.main_hand_item_use_duration - query.frame_alpha + 1.0)) / 10.0, 0.0, 1.0);");
        scripts.add("pre_animation", pre);
        JsonArray active = new JsonArray(); active.add("wield"); scripts.add("animate", active);
        description.add("scripts", scripts);
        return root;
    }
    static JsonObject spear(String identifier, String texture) {
        return spear(identifier,"geometry.spear",texture);
    }
    static void spearGeometry(JsonObject geometry) {
        JsonArray bones=geometry.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
        JsonObject mesh=bones.get(0).getAsJsonObject();
        JsonObject parent=new JsonObject();
        parent.addProperty("name","spear");
        parent.addProperty("binding",mesh.remove("binding").getAsString());
        parent.add("pivot",BedrockPackCompiler.numberArray(0,0,0));
        mesh.addProperty("parent","spear");
        // Match the native texture mesh local orientation. Arbitrary authored grips need client validation.
        mesh.add("rotation",BedrockPackCompiler.numberArray(0,-45,90));
        bones.add(parent);
    }
    static JsonObject spear(String identifier, String geometry, String texture) {
        JsonObject root = base(identifier, geometry, texture);
        JsonObject description = desc(root), animations = new JsonObject();
        animations.addProperty("held", "controller.animation.spear.held");
        animations.addProperty("held_first_person", "animation.spear.held_first_person");
        animations.addProperty("held_third_person", "animation.spear.held_third_person");
        animations.addProperty("hit_controller", "controller.animation.spear.hit");
        animations.addProperty("hit", "animation.spear.hit");
        description.add("animations", animations);
        JsonObject scripts = new JsonObject(); JsonArray active = new JsonArray();
        active.add("held"); active.add("hit_controller"); scripts.add("animate", active); description.add("scripts", scripts);
        JsonObject sounds = new JsonObject(); sounds.addProperty("hit", "item.spear.hit"); description.add("sound_effects", sounds);
        return root;
    }
    private static JsonObject desc(JsonObject root) {
        return root.getAsJsonObject("minecraft:attachable").getAsJsonObject("description");
    }
    private static JsonObject base(String identifier, String geometry, String texture) {
        JsonObject d = new JsonObject(); d.addProperty("identifier", identifier);
        JsonObject materials = new JsonObject(); materials.addProperty("default", "entity_alphatest");
        materials.addProperty("enchanted", "entity_alphatest_glint"); d.add("materials", materials);
        JsonObject textures = new JsonObject(); textures.addProperty("default", texture);
        textures.addProperty("enchanted", "textures/misc/enchanted_item_glint"); d.add("textures", textures);
        JsonObject geometries = new JsonObject(); geometries.addProperty("default", geometry); d.add("geometry", geometries);
        JsonArray controllers = new JsonArray(); controllers.add("controller.render.item_default"); d.add("render_controllers", controllers);
        JsonObject entity = new JsonObject(); entity.add("description", d);
        JsonObject root = new JsonObject(); root.addProperty("format_version", "1.21.0"); root.add("minecraft:attachable", entity);
        return root;
    }
}
