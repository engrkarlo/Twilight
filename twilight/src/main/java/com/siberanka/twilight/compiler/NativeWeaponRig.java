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
        // Keep the existing authored hand pose on the mesh. The native
        // texture-mesh translation (0,24,-27) does not apply to these cubes.
        JsonObject parent=new JsonObject();
        parent.addProperty("name","spear");
        parent.add("pivot",BedrockPackCompiler.numberArray(0,8,0));
        for(JsonElement element:bones) {
            JsonObject mesh=element.getAsJsonObject();
            if(mesh.has("binding")) {
                parent.add("binding",mesh.remove("binding"));
                mesh.addProperty("parent","spear");
            }
        }
        if(!parent.has("binding"))throw new IllegalArgumentException("Spear geometry has no hand binding");
        JsonArray ordered = new JsonArray();
        ordered.add(parent);
        for (JsonElement element : bones) ordered.add(element);
        geometry.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().add("bones", ordered);
    }

    /** Idle/offhand use the already calibrated grip. During use or jab select
     * a complete view-specific pose, never add an unrelated texture-mesh roll. */
    static void authoredSpear(JsonObject attachable,JsonObject poses,String safe) {
        authoredSpear(attachable,poses,safe,"minecraft:diamond_spear");
    }
    // Same material fallback timings used by SpearComponentsBridge. The
    // attachable stays at its proven format version; the kinetic queries
    // require 1.21.130 and are not safe in older-format MoLang programs.
    record SpearTiming(int delay,int dismount,int knockback,int damage) {
        double start(){return Math.max(.2,delay/20.0);}
        double roll(){return start()+dismount/20.0;}
        double lower(){return Math.max(roll()+.3,start()+knockback/20.0);}
        double recover(){return Math.max(lower()+.3,start()+damage/20.0);}
    }
    static SpearTiming spearTiming(String base) {
        return switch(base) {
            case "minecraft:wooden_spear" -> new SpearTiming(15,100,200,300);
            case "minecraft:stone_spear" -> new SpearTiming(14,90,180,275);
            case "minecraft:copper_spear" -> new SpearTiming(13,80,165,250);
            case "minecraft:iron_spear" -> new SpearTiming(12,50,135,225);
            case "minecraft:golden_spear" -> new SpearTiming(14,70,170,275);
            case "minecraft:netherite_spear" -> new SpearTiming(8,50,110,175);
            default -> new SpearTiming(10,60,130,200);
        };
    }
    // Use the same public variable and remaining-use counter as the native
    // player's melee spear FSM; the generic is_using_item flag can lag.
    static final String PLAYER_SPEAR_USE="(variable.item_use_normalized > 0.0 || query.main_hand_item_use_duration > 0.0 || query.is_using_item)";
    static final String PLAYER_SPEAR_ELAPSED="math.max(query.item_in_use_duration, (query.main_hand_item_use_duration > 0.0 && query.main_hand_item_max_duration >= query.main_hand_item_use_duration ? (query.main_hand_item_max_duration - query.main_hand_item_use_duration)/20.0 : 0.0))";
    static String spearArmWeight(SpearTiming timing) {
        String elapsed=PLAYER_SPEAR_ELAPSED;
        return "("+PLAYER_SPEAR_USE+" ? (("+elapsed+" > 0.0 ? math.clamp("+elapsed+"/"+timing.start()+",0.0,1.0) : 1.0)"
                +" * (1.0 - 0.55 * math.clamp(("+elapsed+" - "+timing.lower()+")/0.4,0.0,1.0))"
                +" * (1.0 - math.clamp(("+elapsed+" - "+timing.recover()+")/0.4,0.0,1.0)))"
                +" : math.clamp(math.sin(math.clamp(variable.attack_time*1.5,0.0,1.0)*180.0)*3.0,0.0,1.0))";
    }
    static void authoredSpear(JsonObject attachable,JsonObject poses,String safe,String base) {
        JsonObject d=desc(attachable);
        JsonObject aliases=d.getAsJsonObject("animations");
        JsonObject scripts=d.getAsJsonObject("scripts");
        JsonArray active=scripts.getAsJsonArray("animate");
        JsonArray pre=scripts.has("pre_animation")?scripts.getAsJsonArray("pre_animation"):new JsonArray();
        SpearTiming timing=spearTiming(base);
        // Read the native hand queries in attachable context (as vanilla
        // bow/trident attachables do), plus the owner's PUBLIC use variable.
        // Do not call new kinetic queries from a 1.21.0 attachable.
        JsonArray init=scripts.has("initialize")?scripts.getAsJsonArray("initialize"):new JsonArray();
        init.add("v.twilight_spear_time = 0.0;");
        scripts.add("initialize",init);
        pre.add("v.twilight_spear_using = c.item_slot == 'main_hand' && (q.is_using_item || q.main_hand_item_use_duration > 0.0 || c.owning_entity->v.item_use_normalized > 0.0);");
        pre.add("v.twilight_spear_delay = "+timing.start()+";");
        pre.add("v.twilight_spear_dismount = "+timing.roll()+";");
        pre.add("v.twilight_spear_knockback = "+timing.lower()+";");
        pre.add("v.twilight_spear_damage = "+timing.recover()+";");
        pre.add("v.twilight_spear_elapsed = math.max(q.item_in_use_duration, (q.main_hand_item_use_duration > 0.0 && q.main_hand_item_max_duration >= q.main_hand_item_use_duration ? (q.main_hand_item_max_duration - q.main_hand_item_use_duration)/20.0 : 0.0));");
        // Advance even when the client reports the use flag before the timer.
        // Reset on release so a later use cannot inherit a recovered pose.
        pre.add("v.twilight_spear_time = v.twilight_spear_using ? math.min(v.twilight_spear_damage + 0.4, math.max(v.twilight_spear_elapsed, v.twilight_spear_time + math.clamp(q.delta_time,0.0,0.1))) : 0.0;");
        pre.add("v.twilight_spear_recover = math.clamp((v.twilight_spear_time - v.twilight_spear_damage)/0.4,0.0,1.0);");
        pre.add("v.twilight_spear_charge = v.twilight_spear_using ? math.clamp(v.twilight_spear_time/v.twilight_spear_delay,0.0,1.0)*(1.0-v.twilight_spear_recover) : 0.0;");
        pre.add("v.twilight_spear_roll = v.twilight_spear_using ? math.clamp((v.twilight_spear_time-v.twilight_spear_dismount)/0.35,0.0,1.0)*(1.0-v.twilight_spear_recover) : 0.0;");
        pre.add("v.twilight_spear_lower = v.twilight_spear_using ? math.clamp((v.twilight_spear_time-v.twilight_spear_knockback)/0.4,0.0,1.0)*(1.0-v.twilight_spear_recover) : 0.0;");
        pre.add("v.twilight_spear_jab = v.twilight_spear_using ? 0.0 : math.sin(math.clamp(c.owning_entity->v.attack_time * 1.5,0.0,1.0)*180.0);");
        pre.add("v.twilight_spear_aim = math.max(v.twilight_spear_charge, math.clamp(v.twilight_spear_jab * 3.0,0.0,1.0));");
        scripts.add("pre_animation",pre);
        for(JsonElement e:active)if(e.isJsonObject()) {
            JsonObject condition=e.getAsJsonObject();
            for(String idle:List.of("first_person_right","third_person_right"))
                if(condition.has(idle))condition.addProperty(idle,"("+condition.get(idle).getAsString()+") && v.twilight_spear_aim <= 0.0001");
        }
        aliases.addProperty("held_first_person","animation.twilight."+safe+".spear_first_delta");
        aliases.addProperty("held_third_person","animation.twilight."+safe+".spear_third_delta");
        aliases.addProperty("hit_controller","controller.animation.spear.hit");
        aliases.addProperty("hit","animation.twilight."+safe+".spear_hit_sound");
        JsonObject first=new JsonObject();first.addProperty("held_first_person","c.item_slot == 'main_hand' && c.is_first_person && v.twilight_spear_aim > 0.0001");active.add(first);
        JsonObject third=new JsonObject();third.addProperty("held_third_person","c.item_slot == 'main_hand' && !c.is_first_person && v.twilight_spear_aim > 0.0001");active.add(third);
        JsonObject hit=new JsonObject();hit.addProperty("hit_controller","c.item_slot == 'main_hand'");active.add(hit);
        JsonObject sounds=new JsonObject();sounds.addProperty("hit","item.spear.hit");d.add("sound_effects",sounds);
        // The native hit controller is useful for sound, but its extra
        // texture-mesh Z translation would fight the authored thrust.
        poses.getAsJsonObject("animations").add("animation.twilight."+safe+".spear_hit_sound",JsonParser.parseString("""
            {"loop":false,"animation_length":0.5,"sound_effects":{"0.0":{"effect":"hit"}}}
            """));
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
