/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.source;

import java.util.*;
import java.util.regex.Pattern;

/** Resolve a bounded, literal model argument forwarded through datapack function macros to a display item. */
final class MacroDisplayDiscovery {
    private static final Pattern CALL=Pattern.compile("\\bfunction\\s+([a-z0-9_.-]+:[a-z0-9_./-]+)\\s+\\{");
    private static final Pattern MODEL=Pattern.compile("(?:^|[,{\\s])[\"']?model[\"']?\\s*:\\s*[\"']?([a-z0-9_.-]+:[a-z0-9_./-]+)");
    private static final Pattern FORWARD=Pattern.compile("(?:^|[,{\\s])[\"']?model[\"']?\\s*:\\s*[\"']?\\$\\(model\\)");
    private static final Pattern CARRIER=Pattern.compile("\\bitem\\s*:\\s*\\{\\s*[\"']?id[\"']?\\s*:\\s*[\"']?((?:minecraft:)?[a-z0-9_]+)[\"']?\\s*,\\s*(?:[\"']?count[\"']?\\s*:\\s*\\d+[bBsS]?\\s*,\\s*)?[\"']?components[\"']?\\s*:\\s*\\{\\s*[\"']?(?:minecraft:)?item_model[\"']?\\s*:\\s*[\"']?\\$\\(model\\)");
    record Mapping(String base,String model,String source){}
    private record Invocation(String target,String model,String source){}
    private final Map<String,Set<String>> forward=new TreeMap<>(),direct=new TreeMap<>(),merge=new TreeMap<>();
    private final Set<String> displayContext=new TreeSet<>();
    private final Set<Invocation> calls=new LinkedHashSet<>();
    void accept(String path,String line){
        if(!line.contains("model")||line.stripLeading().startsWith("#"))return;
        String[] parts=path.split("/",4);
        if(parts.length!=4||!Set.of("function","functions").contains(parts[2]))return;
        String function=parts[1]+":"+parts[3].substring(0,parts[3].length()-11);
        var carrier=CARRIER.matcher(line);
        if(line.contains("summon ")&&line.contains("item_display")){
            while(carrier.find())direct.computeIfAbsent(function,k->new TreeSet<>()).add(qualified(carrier.group(1)));
        }else if(line.contains("data merge entity @s")){
            while(carrier.find())merge.computeIfAbsent(function,k->new TreeSet<>()).add(qualified(carrier.group(1)));
        }
        var call=CALL.matcher(line);
        if(!call.find())return;
        String target=call.group(1),arguments=line.substring(call.end()-1);
        if(line.substring(0,call.start()).contains("summon item_display")||
                line.substring(0,call.start()).contains("summon minecraft:item_display"))displayContext.add(target);
        if(FORWARD.matcher(arguments).find()&&forward.size()<8192)
            forward.computeIfAbsent(function,k->new TreeSet<>()).add(target);
        var literal=MODEL.matcher(arguments);
        while(literal.find()&&calls.size()<8192)
            calls.add(new Invocation(target,literal.group(1),path));
    }
    Set<Mapping> finish(){
        Set<Mapping> result=new LinkedHashSet<>();
        Map<String,Set<String>> memo=new HashMap<>();
        for(Invocation call:calls){
            Set<String> bases=memo.computeIfAbsent(call.target(),target->resolve(target,new HashSet<>(),0));
            for(String base:bases){
                result.add(new Mapping(base,call.model(),call.source()));
                if(result.size()>=8192)return result;
            }
        }
        return result;
    }
    private Set<String> resolve(String function,Set<String> active,int depth){
        if(depth>16||!active.add(function)||active.size()>128)return Set.of();
        Set<String> result=new TreeSet<>(direct.getOrDefault(function,Set.of()));
        if(displayContext.contains(function))result.addAll(merge.getOrDefault(function,Set.of()));
        for(String next:forward.getOrDefault(function,Set.of()))result.addAll(resolve(next,active,depth+1));
        active.remove(function);return result;
    }
    private static String qualified(String value){return value.contains(":")?value:"minecraft:"+value;}
}
