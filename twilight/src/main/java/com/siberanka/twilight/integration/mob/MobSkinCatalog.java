/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.integration.mob;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

/** Stable, pack-local rules for native Bedrock mob skins. Zero always means vanilla. */
public final class MobSkinCatalog {
    public static final String PATH="twilight/mob_skins.json";
    public static final String PROPERTY="twilight:mob_skin";
    public static final String LEVEL_PROPERTY="twilight:mob_skin_level";
    public static final int MAX_ID=32767;
    public record Choice(int id,int weight) {}
    public record Rule(String variant,Set<String> biomes,String tag,List<Choice> choices) {
        public Rule { biomes=Set.copyOf(biomes);choices=List.copyOf(choices); }
        boolean matches(String variantKey,String biome,Set<String> tags) {
            if(variant!=null&&!variant.equals(variantKey))return false;
            if(!biomes.isEmpty()&&(biome==null||!biomes.contains(biome)))return false;
            if(tag==null)return true;
            boolean start=tag.startsWith("*"),end=tag.endsWith("*");
            String literal=tag.replace("*","");
            if(literal.isEmpty())return false;
            return tags.stream().anyMatch(t->start&&end?t.contains(literal):start?t.endsWith(literal):end?t.startsWith(literal):t.equals(literal));
        }
        int choose(UUID entity) {
            int total=choices.stream().mapToInt(Choice::weight).sum();
            if(total<=0)return 0;
            int pick=Math.floorMod(entity.hashCode(),total);
            for(Choice choice:choices){pick-=choice.weight();if(pick<0)return choice.id();}
            return 0;
        }
    }
    public record Mob(String bedrock,String property,List<Rule> rules) {
        public Mob(String bedrock,List<Rule> rules){this(bedrock,PROPERTY,rules);}
        public Mob { rules=List.copyOf(rules); }
        public int select(UUID uuid,String variant,String biome,Set<String> tags) {
            for(Rule rule:rules)if(rule.matches(variant,biome,tags))return rule.choose(uuid);
            return 0;
        }
    }
    private final Map<String,Mob> mobs;
    public MobSkinCatalog(Map<String,Mob> mobs){this.mobs=Map.copyOf(mobs);}
    public Map<String,Mob> mobs(){return mobs;}
    public boolean isEmpty(){return mobs.isEmpty();}
    public List<String> channels(String type){return mobs.keySet().stream().filter(k->k.equals(type)||k.startsWith(type+"#")).sorted().toList();}
    public static MobSkinCatalog read(Path pack) throws IOException {
        if(!Files.isRegularFile(pack))return new MobSkinCatalog(Map.of());
        try(ZipFile zip=new ZipFile(pack.toFile())){
            var entry=zip.getEntry(PATH);
            if(entry==null)return new MobSkinCatalog(Map.of());
            if(entry.getSize()>2*1024*1024)throw new IOException("Mob skin catalog too large");
            try(var input=zip.getInputStream(entry)){
                byte[] bytes=input.readNBytes(2*1024*1024+1);
                if(bytes.length>2*1024*1024)throw new IOException("Mob skin catalog too large");
                return parse(JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject());
            }
        }catch(RuntimeException bad){throw new IOException("Invalid mob skin catalog",bad);}
    }
    public JsonObject toJson(){
        JsonObject root=new JsonObject(),all=new JsonObject();
        root.addProperty("format",1);
        for(var entry:new TreeMap<>(mobs).entrySet()){
            JsonObject mob=new JsonObject();mob.addProperty("bedrock",entry.getValue().bedrock());mob.addProperty("property",entry.getValue().property());
            JsonArray rules=new JsonArray();
            for(Rule rule:entry.getValue().rules()){
                JsonObject r=new JsonObject();
                if(rule.variant()!=null)r.addProperty("variant",rule.variant());
                if(rule.tag()!=null)r.addProperty("tag",rule.tag());
                JsonArray biomes=new JsonArray();new TreeSet<>(rule.biomes()).forEach(biomes::add);r.add("biomes",biomes);
                JsonArray choices=new JsonArray();
                for(Choice choice:rule.choices()){
                    JsonObject c=new JsonObject();c.addProperty("id",choice.id());c.addProperty("weight",choice.weight());choices.add(c);
                }
                r.add("choices",choices);rules.add(r);
            }
            mob.add("rules",rules);all.add(entry.getKey(),mob);
        }
        root.add("mobs",all);return root;
    }
    static MobSkinCatalog parse(JsonObject root){
        if(root.get("format").getAsInt()!=1)throw new IllegalArgumentException("Unsupported skin catalog format");
        Map<String,Mob> all=new TreeMap<>();
        for(var entry:root.getAsJsonObject("mobs").entrySet()){
            if(all.size()>=32)break;
            JsonObject mob=entry.getValue().getAsJsonObject();
            List<Rule> rules=new ArrayList<>();
            for(JsonElement e:mob.getAsJsonArray("rules")){
                if(rules.size()>=128)break;
                JsonObject r=e.getAsJsonObject();
                Set<String> biomes=new TreeSet<>();r.getAsJsonArray("biomes").forEach(b->biomes.add(b.getAsString()));
                List<Choice> choices=new ArrayList<>();
                for(JsonElement c:r.getAsJsonArray("choices")){
                    if(choices.size()>=64)break;
                    JsonObject choice=c.getAsJsonObject();int id=choice.get("id").getAsInt(),weight=choice.get("weight").getAsInt();
                    if(id>=0&&id<=MAX_ID&&weight>0&&weight<=10000)choices.add(new Choice(id,weight));
                }
                if(!choices.isEmpty())rules.add(new Rule(r.has("variant")?r.get("variant").getAsString():null,biomes,
                        r.has("tag")?r.get("tag").getAsString():null,choices));
            }
            String property=mob.has("property")?mob.get("property").getAsString():PROPERTY;
            if(!Set.of(PROPERTY,LEVEL_PROPERTY).contains(property))continue;
            if(!rules.isEmpty())all.put(entry.getKey(),new Mob(mob.get("bedrock").getAsString(),property,rules));
        }
        return new MobSkinCatalog(all);
    }
}
