/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Extend the pinned native player animation conditions to the actual mapped custom weapons. */
final class PlayerWeaponAnimations {
    private PlayerWeaponAnimations() {}
    static final String CONTROLLER="animation_controllers/player.animation_controllers.json";
    private static final Pattern NAME=Pattern.compile("query\\.get_equipped_item_name(\\('off_hand'\\))?\\s*(==|!=)\\s*'(bow|crossbow|shield)'");
    static Set<String> ids(JsonObject mappings,String base) {
        Set<String> result=new TreeSet<>();
        if(mappings.has("minecraft:"+base))for(JsonElement e:mappings.getAsJsonArray("minecraft:"+base)){
            String id=e.getAsJsonObject().get("bedrock_identifier").getAsString();
            if(id.matches("twilight:[a-z0-9_]+"))result.add(id);
        }
        return result;
    }
    static String any(String slot,Collection<String> ids) {
        if(ids.isEmpty())return "0.0";
        List<String> parts=new ArrayList<>(),group=new ArrayList<>();
        for(String id:new TreeSet<>(ids)) {
            if(!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))continue;
            group.add("'"+id+"'");
            if(group.size()==12){parts.add(call(slot,group));group.clear();}
        }
        if(!group.isEmpty())parts.add(call(slot,group));
        return parts.isEmpty()?"0.0":"("+String.join(" || ",parts)+")";
    }
    private static String call(String slot,List<String> group) {
        return "query.is_item_name_any('slot.weapon."+slot+"', "+String.join(", ",group)+")";
    }
    static String rewrite(String expression,Map<String,Set<String>> weapons) {
        Matcher matcher=NAME.matcher(expression);StringBuffer output=new StringBuffer();
        while(matcher.find()) {
            // The native crossbow FSM assumes native item identity and charge
            // lifecycle. Never enroll custom identifiers in its transitions.
            if (matcher.group(3).equals("crossbow")) continue;
            Set<String> ids=weapons.getOrDefault(matcher.group(3),Set.of());
            if(ids.isEmpty())continue;
            String vanilla=matcher.group().replace("!=","==");
            String custom=any(matcher.group(1)==null?"mainhand":"offhand",ids);
            String replacement="("+vanilla+" || "+custom+")";
            if(matcher.group(2).equals("!="))replacement="!"+replacement;
            matcher.appendReplacement(output,Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(output);
        String bow=any("mainhand",weapons.getOrDefault("bow",Set.of()));
        if(!bow.equals("0.0"))output=new StringBuffer(output.toString().replace(
                "query.is_item_name_any('slot.weapon.mainhand', 'minecraft:bow')",
                "(query.is_item_name_any('slot.weapon.mainhand', 'minecraft:bow') || "+bow+")"));
        String spear=any("mainhand",weapons.getOrDefault("spear",Set.of()));
        // Preserve native spear detection and extend only the equipped-item
        // predicate. All vanilla swimming/attack exclusions follow it.
        if(!spear.equals("0.0"))return output.toString().replace("variable.melee_spear_equipped",
                "(variable.melee_spear_equipped || "+spear+")");
        return output.toString();
    }
    static void write(BedrockReference reference,JsonObject mappings,Set<String> visibleOffhand,
                      Map<String,byte[]> files,List<String> notices) {
        Map<String,Set<String>> weapons=new TreeMap<>();
        for(String type:List.of("bow","crossbow","shield","trident"))weapons.put(type,ids(mappings,type));
        Set<String> spears=new TreeSet<>();
        for(String base:mappings.keySet())if(NativeWeaponRig.spear(base))
            spears.addAll(ids(mappings,base.substring("minecraft:".length())));
        weapons.put("spear",spears);
        if(weapons.values().stream().allMatch(Set::isEmpty)&&visibleOffhand.isEmpty())return;
        // Do not overwrite a player controller supplied by another compiler stage.
        if(files.containsKey(CONTROLLER)){notices.add("Custom weapon player animation patch skipped: controller already supplied");return;}
        try {
            var source=reference.read(CONTROLLER);
            if(source.isEmpty()){notices.add("Custom weapon player animation patch unavailable: native reference missing");return;}
            JsonObject root=JsonParser.parseString(new String(source.get(),StandardCharsets.UTF_8)).getAsJsonObject();
            patch(root,weapons,visibleOffhand);
            files.put(CONTROLLER,BedrockPackCompiler.jsonBytes(root));
        } catch(IOException | RuntimeException failure) {
            notices.add("Custom weapon player animation patch unavailable: "+failure.getMessage());
        }
    }
    static void patch(JsonObject root,Map<String,Set<String>> weapons,Set<String> visibleOffhand) {
        JsonObject states=root.getAsJsonObject("animation_controllers").getAsJsonObject("controller.animation.player.root").getAsJsonObject("states");
        JsonArray third=states.getAsJsonObject("third_person").getAsJsonArray("animations");
        JsonArray first=states.getAsJsonObject("first_person").getAsJsonArray("animations");
        walk(root,weapons);
        String trident=any("mainhand",weapons.getOrDefault("trident",Set.of()));
        String customTrident="(query.is_using_item && "+trident+")";
        String customBow="(query.is_using_item && "+any("mainhand",weapons.getOrDefault("bow",Set.of()))+")";
        if(!trident.equals("0.0")) {
            extend(third,"brandish_spear",customTrident);
            for(JsonElement e:third)if(e.isJsonObject()&&e.getAsJsonObject().has("use_item_progress")){
                JsonObject entry=e.getAsJsonObject();
                entry.addProperty("use_item_progress","("+entry.get("use_item_progress").getAsString()+") && !"+customTrident);
            }
        }
        if(!weapons.getOrDefault("bow",Set.of()).isEmpty())extend(third,"third_person_bow_equipped",customBow);
        String crossbow=any("mainhand",weapons.getOrDefault("crossbow",Set.of()));
        if (!crossbow.equals("0.0")) {
            String charging="("+crossbow+" && query.is_using_item && query.item_remaining_use_duration > 0.0 && !query.item_is_charged)";
            String charged="("+crossbow+" && !query.is_using_item && query.item_is_charged)";
            extend(first,"first_person_crossbow_equipped",charging);
            append(third,"third_person_crossbow_equipped",charging);
            append(third,"crossbow_hold",charged);
        }
        // A map pose is not a generic offhand pose. It moves the hand across
        // the camera and interferes with shield/bow/crossbow animation.
        // Ordinary custom offhand attachables use their own hand binding.
    }
    private static void append(JsonArray animations,String name,String condition) {
        JsonObject entry=new JsonObject(); entry.addProperty(name,condition); animations.add(entry);
    }
    private static void extend(JsonArray animations,String name,String condition) {
        for(JsonElement e:animations)if(e.isJsonObject()&&e.getAsJsonObject().has(name)){
            JsonObject entry=e.getAsJsonObject();
            entry.addProperty(name,"("+entry.get(name).getAsString()+") || "+condition);
            return;
        }
    }
    private static void walk(JsonElement node,Map<String,Set<String>> weapons){
        if(node instanceof JsonObject obj)for(var e:obj.entrySet()){
            JsonElement value=e.getValue();
            if(value.isJsonPrimitive()&&value.getAsJsonPrimitive().isString())e.setValue(new JsonPrimitive(rewrite(value.getAsString(),weapons)));
            else walk(value,weapons);
        }else if(node instanceof JsonArray arr)for(int i=0;i<arr.size();i++){
            JsonElement value=arr.get(i);
            if(value.isJsonPrimitive()&&value.getAsJsonPrimitive().isString())arr.set(i,new JsonPrimitive(rewrite(value.getAsString(),weapons)));
            else walk(value,weapons);
        }
    }
}
