/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** A native trident entity keeps its physics and selects geometry from its carried item. */
final class TridentProjectiles {
    static final String PROPERTY = "twilight:trident_variant";
    static final String CATALOG = "twilight/trident-projectiles.json";
    private static final String ENTITY = "entity/thrown_trident.entity.json";
    private static final String CONTROLLER = "controller.render.twilight.trident_projectile";
    private record Variant(String selector, String safe, JsonObject geometry, byte[] texture) {}
    private final Map<String, Variant> variants = new TreeMap<>();

    void add(ItemCandidate candidate, String safe, JsonObject geometry, byte[] texture) {
        String selector = candidate.customModelData().isPresent() ? "cmd=" + candidate.customModelData().getAsInt()
                : "model=" + candidate.mappingModel();
        if (variants.size() >= 256) return;
        JsonObject copy = geometry.deepCopy();
        // A projectile has no item slot: the model must be bound to the native
        // projectile actor, not the player's hand. Retain original cube pivots.
        for (JsonElement element : copy.getAsJsonArray("minecraft:geometry")) {
            for (JsonElement bone : element.getAsJsonObject().getAsJsonArray("bones")) {
                bone.getAsJsonObject().remove("binding");
            }
        }
        variants.putIfAbsent(selector, new Variant(selector, safe, copy, texture));
    }

    void write(BedrockReference reference, Map<String, byte[]> files, List<String> notices) {
        if (variants.isEmpty()) return;
        try {
            files.putAll(compile());
            notices.add("custom trident projectile actors: " + variants.size());
        } catch (RuntimeException failure) {
            notices.add("custom trident projectiles unavailable: " + failure.getMessage());
        }
    }

    /** Use an ordinary custom client entity, not the hardcoded native thrown-trident renderer. */
    Map<String,byte[]> compile() {
        Map<String,byte[]> result=new LinkedHashMap<>();
        JsonObject selectors=new JsonObject();
        int index=0;
        for(Variant v:variants.values()) {
            String actor="twilight:trident_projectile_"+(++index);
            String safe="trident_projectile_"+index;
            String geometryId=v.geometry().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                    .getAsJsonObject("description").get("identifier").getAsString();
            String texturePath="textures/twilight/"+v.safe()+"_flight";
            JsonObject mesh=v.geometry().deepCopy();
            JsonArray bones=mesh.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
            JsonObject flight=new JsonObject();flight.addProperty("name","twilight_flight");
            flight.add("pivot",BedrockPackCompiler.numberArray(0,8,0));
            for(JsonElement e:bones)if(!e.getAsJsonObject().has("parent"))e.getAsJsonObject().addProperty("parent","twilight_flight");
            flight.addProperty("parent","twilight_yaw");
            JsonObject yaw=new JsonObject();yaw.addProperty("name","twilight_yaw");
            yaw.add("pivot",BedrockPackCompiler.numberArray(0,8,0));
            JsonArray ordered=new JsonArray();ordered.add(yaw);ordered.add(flight);
            for(JsonElement bone:bones)ordered.add(bone);
            mesh.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().add("bones",ordered);
            result.put("models/entity/geometry."+v.safe()+"_flight.geo.json",BedrockPackCompiler.jsonBytes(mesh));
            result.put(texturePath+".png",v.texture());
            JsonObject d=new JsonObject();d.addProperty("identifier",actor);
            JsonObject materials=new JsonObject();materials.addProperty("default","entity_alphatest");d.add("materials",materials);
            JsonObject textures=new JsonObject();textures.addProperty("default",texturePath);d.add("textures",textures);
            JsonObject geometry=new JsonObject();geometry.addProperty("default",geometryId);d.add("geometry",geometry);
            JsonObject aliases=new JsonObject();aliases.addProperty("flight","animation.twilight.trident_projectile.flight");d.add("animations",aliases);
            JsonObject scripts=new JsonObject();
            JsonArray initialize=new JsonArray();
            initialize.add("v.twilight_ready = 0.0;");
            initialize.add("v.twilight_world_yaw = query.body_y_rotation - query.target_y_rotation;");
            initialize.add("v.twilight_pitch = -90.0 - query.target_x_rotation;");
            initialize.add("v.twilight_speed = 0.0;");
            scripts.add("initialize",initialize);
            JsonArray pre=new JsonArray();
            // Temporary Molang variables are scoped to one expression. Keep
            // position sampling, angle calculations and state writes together.
            // Cache WORLD yaw, not the actor-relative yaw. The custom actor
            // can change body rotation when the Java trident sticks to a wall.
            // Recompute the local compensation on every frame, including rest.
            // Reject tiny and sharply decelerating impact samples; the next
            // meaningful flight (e.g. Loyalty return) can establish a new angle.
            // For a +Y shaft: -90 degrees is horizontal, -180 down, 0 up.
            // Keep the signed elevation instead of reversing its vertical component.
            pre.add("t.x = query.position(0); t.y = query.position(1); t.z = query.position(2); "
                    + "t.dx = v.twilight_ready ? t.x - v.twilight_x : 0.0; t.dy = v.twilight_ready ? t.y - v.twilight_y : 0.0; t.dz = v.twilight_ready ? t.z - v.twilight_z : 0.0; "
                    + "t.h = math.sqrt(t.dx*t.dx + t.dz*t.dz); t.distance = t.h*t.h + t.dy*t.dy; "
                    + "t.speed = math.sqrt(t.distance) / math.max(query.delta_time, 0.001); "
                    + "t.valid = t.distance > 0.000001 && t.distance < 64.0 && t.speed > 0.5 && t.speed >= v.twilight_speed * 0.25; "
                    + "v.twilight_world_yaw = t.valid && t.h > 0.001 ? math.atan2(t.dx, t.dz) : v.twilight_world_yaw; "
                    + "v.twilight_pitch = t.valid ? -90.0 + math.atan2(t.dy,t.h) : v.twilight_pitch; "
                    + "v.twilight_speed = t.valid ? t.speed : 0.0; "
                    + "v.twilight_yaw = v.twilight_world_yaw - query.body_y_rotation; "
                    + "v.twilight_x = t.x; v.twilight_y = t.y; v.twilight_z = t.z; v.twilight_ready = 1.0;");
            scripts.add("pre_animation",pre);
            JsonArray active=new JsonArray();active.add("flight");scripts.add("animate",active);d.add("scripts",scripts);
            JsonArray controllers=new JsonArray();controllers.add("controller.render.default");d.add("render_controllers",controllers);
            JsonObject client=new JsonObject();client.add("description",d);
            JsonObject root=new JsonObject();root.addProperty("format_version","1.10.0");root.add("minecraft:client_entity",client);
            result.put("entity/"+safe+".entity.json",BedrockPackCompiler.jsonBytes(root));
            selectors.addProperty(v.selector(),index);
        }
        // The custom client actor tracks its own motion and retains the
        // last nonzero flight angle at impact. Separate bones keep yaw
        // world-aligned while pitch tilts the mesh.
        JsonObject animation=JsonParser.parseString("""
            {"format_version":"1.8.0","animations":{"animation.twilight.trident_projectile.flight":{
            "loop":true,"bones":{"twilight_yaw":{"rotation":[0,"v.twilight_yaw",0]},"twilight_flight":{"rotation":["v.twilight_pitch",0,0]}}}}}
            """).getAsJsonObject();
        result.put("animations/twilight_trident_projectile.animation.json",BedrockPackCompiler.jsonBytes(animation));
        JsonObject catalog=new JsonObject();catalog.addProperty("format",2);catalog.add("selectors",selectors);
        result.put(CATALOG,BedrockPackCompiler.jsonBytes(catalog));
        // Ordinary tridents use the client's untouched vanilla entity definition.
        return result;
    }
}
