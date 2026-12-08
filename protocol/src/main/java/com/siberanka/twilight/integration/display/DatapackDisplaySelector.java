/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.integration.display;

import com.google.gson.*;
import java.io.IOException;
import java.util.*;

/** Server-side selection of a placed datapack model, independent of Bedrock's inventory item ID. */
public final class DatapackDisplaySelector {
    private DatapackDisplaySelector(){}
    public record Predicate(String type,int index,boolean flag,double threshold,String value){
        boolean test(List<Boolean> flags,List<Float> floats,List<String> strings){
            return switch(type){
                case "condition" -> (index<flags.size()&&Boolean.TRUE.equals(flags.get(index)))==flag;
                case "range_dispatch" -> (index<floats.size()?floats.get(index):0f)>=threshold;
                case "match" -> index<strings.size()&&Objects.equals(value,strings.get(index));
                default -> false;
            };
        }
    }
    public record Rule(DisplayIndex.Variant variant,int priority,List<Predicate> predicates){}
    public static DisplayIndex.Variant select(List<Rule> rules,List<Boolean> flags,List<Float> floats,List<String> strings){
        for(Rule rule:rules){
            boolean match=true;
            for(Predicate predicate:rule.predicates())if(!predicate.test(flags,floats,strings)){match=false;break;}
            if(match)return rule.variant();
        }
        return null;
    }
    static Map<String,List<Rule>> read(JsonObject object,Map<String,DisplayIndex.Variant> variants) throws IOException{
        Map<String,List<Rule>> result=new HashMap<>();int total=0;
        for(var entry:object.entrySet()){
            if(!entry.getKey().matches("minecraft:[a-z0-9_./-]{1,256}\\|[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,256}"))
                throw new IOException("Invalid datapack display selector key");
            JsonArray list=entry.getValue().getAsJsonArray();
            if(list.size()>4096||(total+=list.size())>DisplayIndex.MAX_VARIANTS)throw new IOException("Too many datapack display rules");
            List<Rule> rules=new ArrayList<>();
            for(JsonElement raw:list){
                JsonObject rule=raw.getAsJsonObject();
                var variant=variants.get(rule.get("item").getAsString());
                if(variant==null)throw new IOException("Datapack display selector references missing variant");
                List<Predicate> predicates=new ArrayList<>();
                JsonArray tests=rule.getAsJsonArray("predicates");
                if(tests.size()>32)throw new IOException("Too many display predicates");
                for(JsonElement value:tests){
                    JsonObject p=value.getAsJsonObject();
                    if(!"custom_model_data".equals(p.get("property").getAsString()))throw new IOException("Unsupported display predicate");
                    int index=p.has("index")?p.get("index").getAsInt():0;
                    if(index<0||index>1024)throw new IOException("Invalid display predicate index");
                    String type=p.get("type").getAsString();
                    if(!Set.of("condition","range_dispatch","match").contains(type))throw new IOException("Unknown display predicate");
                    double threshold=p.has("threshold")?p.get("threshold").getAsDouble():0;
                    if(!Double.isFinite(threshold))throw new IOException("Invalid display threshold");
                    predicates.add(new Predicate(type,index,!p.has("expected")||p.get("expected").getAsBoolean(),threshold,
                        p.has("value")?p.get("value").getAsString():null));
                }
                rules.add(new Rule(variant,rule.get("priority").getAsInt(),List.copyOf(predicates)));
            }
            rules.sort(Comparator.comparingInt(Rule::priority).reversed());
            result.put(entry.getKey(),List.copyOf(rules));
        }
        return Map.copyOf(result);
    }
}
