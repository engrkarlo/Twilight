/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.siberanka.twilight.source.*;
import java.util.*;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** Match provider armour by actual model icon and exact companion layer pair, never by display name. */
final class ProviderWearables {
    private final ResourceIndex resources;
    private final Map<String,Set<String>> hats=new HashMap<>();
    record Match(CustomItemDescriptor.Equipment equipment,String sprite) {}
    ProviderWearables(ResourceIndex resources) {
        this.resources=resources;
        for(String provider:List.of("oraxen","nexo")) {
            for(String path:resources.pathsStartingWith("provider-data/"+provider+"/items/")) {
                if(!path.endsWith(".yml")&&!path.endsWith(".yaml"))continue;
                try {
                    var asset=resources.find(path).orElseThrow();
                    if(asset.size()>1_048_576)continue;
                    LoaderOptions opts=new LoaderOptions();opts.setMaxAliasesForCollections(20);opts.setNestingDepthLimit(40);opts.setCodePointLimit(1_048_576);
                    String yaml=asset.readUtf8().replaceAll("(?m)^[\\u200B-\\u200F\\uFEFF]+[ \\t]*$","");
                    if(!(new Yaml(new SafeConstructor(opts)).load(yaml) instanceof Map<?,?> items))continue;
                    for(var entry:items.entrySet()) {
                        if(!(entry.getValue() instanceof Map<?,?> item))continue;
                        if(!(item.get("Mechanics") instanceof Map<?,?> mechanics) || !(mechanics.get("hat") instanceof Map<?,?> hat)
                                || !Boolean.TRUE.equals(hat.get("enabled")))continue;
                        if(!(item.get("Pack") instanceof Map<?,?> pack) || !(pack.get("model") instanceof String model))continue;
                        String base=String.valueOf(item.get("material")).toLowerCase(Locale.ROOT);
                        if(!base.contains(":"))base="minecraft:"+base;
                        hats.computeIfAbsent(base,k->new HashSet<>()).add(JavaModelResolver.qualified(model,"minecraft"));
                        if(pack.get("custom_model_data") instanceof Number cmd)hats.get(base).add("cmd="+cmd.intValue());
                    }
                }catch(Exception ignored){/* malformed metadata must not affect ordinary items */}
            }
        }
    }
    Match match(ItemCandidate candidate, ResolvedJavaModel icon, CustomItemDescriptor.Equipment equipment) {
        if(equipment!=null && equipment.assetId().filter(id->!id.startsWith("minecraft:")).isPresent())return null;
        String slot=equipment==null?slot(candidate.baseItem()):equipment.slot();
        if(slot==null && icon.isThreeDimensional()) {
            Set<String> keys=hats.getOrDefault(candidate.baseItem(),Set.of());
            boolean hat=candidate.visualModels().stream().map(id->JavaModelResolver.qualified(id,"minecraft")).anyMatch(keys::contains)
                    || candidate.customModelData().isPresent()&&keys.contains("cmd="+candidate.customModelData().getAsInt());
            if(hat)return new Match(new CustomItemDescriptor.Equipment("head",Optional.empty()),null);
        }
        if(slot==null || !Set.of("head","chest","legs","feet").contains(slot))return null;
        String part=switch(slot){case "head"->"helmet";case "chest"->"chestplate";case "legs"->"leggings";default->"boots";};
        Set<String> matches=new TreeSet<>();
        for(String texture:BedrockPackCompiler.flatLayers(icon)) {
            String id=JavaModelResolver.qualified(texture,"minecraft");
            int colon=id.indexOf(':');
            if(colon<0 || id.contains(".."))continue;
            String tail=id.substring(colon+1);
            if(!tail.matches("[a-z0-9_./-]+"))continue;
            String suffix="_"+part;
            if(tail.endsWith("_icon"))tail=tail.substring(0,tail.length()-5);
            if(!tail.endsWith(suffix))continue;
            String stem=id.substring(0,colon+1)+tail.substring(0,tail.length()-suffix.length());
            for(String sep:List.of("_armor_layer_","_armour_layer_","_layer_")) {
                String one=stem+sep+"1",two=stem+sep+"2";
                if(resources.find(JavaModelResolver.texturePath(one)).isPresent()&&resources.find(JavaModelResolver.texturePath(two)).isPresent())
                    matches.add(slot.equals("legs")?two:one);
            }
        }
        if(matches.size()!=1)return null;
        return new Match(new CustomItemDescriptor.Equipment(slot,Optional.empty()),matches.iterator().next());
    }
    static String slot(String base) {
        if(base.endsWith("_helmet"))return "head";
        if(base.endsWith("_chestplate"))return "chest";
        if(base.endsWith("_leggings"))return "legs";
        if(base.endsWith("_boots"))return "feet";
        return null;
    }
}
