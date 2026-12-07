/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import com.siberanka.twilight.dialog.GraphicalBody;
import com.siberanka.twilight.source.ResourceIndex;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

/** A bounded offline candidate finder, not a Minecraft command interpreter.
 * It reads real dialog components and literal macro assignments. No functions
 * execute during conversion; an exact runtime scene match is still required. */
final class DialogSceneSources {
    private static final Pattern MACRO=Pattern.compile("\\$\\(([a-zA-Z0-9_-]+)\\)");
    private static final String QUOTED="(\"(?:\\\\.|[^\"\\\\])*\")";
    private static final Pattern DEFAULT=Pattern.compile("([a-zA-Z0-9_-]+)\\s*:\\s*"+QUOTED);
    private static final Pattern ASSIGN=Pattern.compile("([a-zA-Z0-9_-]+)\\s+set value\\s+"+QUOTED);
    private record Template(String namespace,String source,String component) {}
    private DialogSceneSources(){}

    static List<List<GraphicalBody.Run>> collect(ResourceIndex index,Map<String,String> lang,List<String> notices){
        var defaults=new HashMap<String,LinkedHashSet<String>>();
        var assignments=new HashMap<String,LinkedHashSet<String>>();
        var templates=new ArrayList<Template>();
        var functions=new LinkedHashMap<String,String>();
        int count=0;long bytes=0;
        for(String path:new TreeSet<>(index.paths())){
            if(!path.startsWith("data/")||!(path.endsWith(".mcfunction")||path.contains("/dialog/")&&path.endsWith(".json")))continue;
            if(++count>20_000||bytes>32_000_000)break;
            try{
                var asset=index.find(path).orElseThrow();
                if(asset.size()>128_000)continue;
                bytes+=asset.size();
                String ns=path.split("/")[1]+":",text=asset.readUtf8();
                if(path.endsWith(".json")){
                    String contents=contents(text);
                    if(contents!=null&&templates.size()<256)templates.add(new Template(ns,path,contents));
                    continue;
                }
                functions.put(path,text);
                for(String line:text.split("\n")){
                    if(line.contains("data merge storage ")) capture(defaults,ns,DEFAULT,line);
                    if(line.contains("data modify storage ")) capture(assignments,ns,ASSIGN,line);
                    if(line.contains("dialog show ")&&templates.size()<256){
                        String contents=contents(line);
                        if(contents!=null)templates.add(new Template(ns,path,contents));
                    }
                }
            }catch(IOException|RuntimeException ignored){}
        }
        var ordered=DialogPageOrder.discover(index,functions,notices);
        var result=new LinkedHashMap<String,List<GraphicalBody.Run>>();
        var numbered=new LinkedHashMap<String,List<GraphicalBody.Run>>();
        // Prefer complete static definitions; finite macro domains are candidates, not promises.
        templates.sort(Comparator.comparingInt(t->macroCount(t.component)));
        for(var template:templates){
            var page=ordered.get(template.source);
            var destination=page!=null&&page.number()>0?numbered:result;
            int limit=destination==numbered?128:256;
            if(destination.size()>=limit)continue;
            var names=new LinkedHashSet<String>();
            var matcher=MACRO.matcher(template.component);
            while(matcher.find())names.add(matcher.group(1));
            if(names.size()>12)continue;
            var domains=new LinkedHashMap<String,List<String>>();
            boolean known=true;
            for(String name:names){
                var choices=new LinkedHashSet<String>();
                choices.addAll(defaults.getOrDefault(template.namespace+name,new LinkedHashSet<>()));
                choices.addAll(assignments.getOrDefault(template.namespace+name,new LinkedHashSet<>()));
                if(page!=null&&page.number()>0){
                    if(name.equals("current_page")){
                        choices.clear();choices.add(Integer.toString(page.number()));
                    }else if(name.equals("page_number_width")&&choices.containsAll(List.of("single","double","triple"))){
                        choices.clear();choices.add(page.number()<10?"single":page.number()<100?"double":"triple");
                    }else if(page.activeState()!=null&&choices.size()==2&&choices.containsAll(List.of("idle","active"))){
                        choices.clear();choices.add(name.equals(page.activeState())?"active":"idle");
                    }
                }
                if(choices.isEmpty()||choices.size()>8){known=false;break;}
                domains.put(name,List.copyOf(choices));
            }
            if(!known)continue;
            // Many packs use idle/active states for mutually exclusive tabs. Candidate
            // generation prefers 0/1 active, but runtime matching still verifies all glyphs.
            var variants=new ArrayList<String>();
            expand(template.component,new ArrayList<>(domains.entrySet()),0,0,variants);
            int matched=0;
            for(String variant:variants){
                try{
                    var artwork=GraphicalBody.resolveArtwork(toNbt(JsonParser.parseString(withoutTrailingCommas(variant))),lang::get);
                    if(artwork==null||artwork.runs().isEmpty()
                            ||artwork.runs().stream().allMatch(r->r.font().equals("minecraft:default")))continue;
                    String key=GraphicalBody.key(artwork.runs());
                    if(destination.putIfAbsent(key,artwork.runs())==null)matched++;
                    if(destination.size()>=limit)break;
                }catch(RuntimeException invalid){}
            }
            if(matched>0)notices.add("dialog source candidates "+template.source+": "+matched);
        }
        result.putAll(numbered);
        return List.copyOf(result.values());
    }

    private static int macroCount(String text){
        var m=MACRO.matcher(text);var keys=new HashSet<String>();
        while(m.find())keys.add(m.group(1));return keys.size();
    }

    private static void capture(Map<String,LinkedHashSet<String>> target,String ns,Pattern pattern,String line){
        if(target.size()>4096)return;
        var m=pattern.matcher(line);
        while(m.find()){
            try{
                String value=JsonParser.parseString(m.group(2)).getAsString();
                if(value.length()>2048||value.contains("$("))continue;
                var set=target.computeIfAbsent(ns+m.group(1),k->new LinkedHashSet<>());
                if(set.size()<9)set.add(value);
            }catch(RuntimeException invalid){}
        }
    }

    private static void expand(String text,List<Map.Entry<String,List<String>>> domains,int at,int active,List<String> out){
        if(out.size()>=64||text.length()>32_768)return;
        if(at==domains.size()){out.add(text);return;}
        var domain=domains.get(at);
        boolean state=domain.getValue().size()==2&&domain.getValue().contains("idle")&&domain.getValue().contains("active");
        List<String> choices=state && active==0?List.of("active","idle"):domain.getValue();
        for(String value:choices){
            int next=active+(state&&value.equals("active")?1:0);
            if(next>1)continue;
            expand(text.replace("$("+domain.getKey()+")",value),domains,at+1,next,out);
        }
    }

    /** Extract the first complete contents object/list from JSON or SNBT, including quoted braces.
     * Macro tokens do not contain brackets, so the same scanner works before substitution. */
    static String contents(String source){
        var m=Pattern.compile("(?:\"contents\"|'contents'|\\bcontents)\\s*:\\s*").matcher(source);
        if(!m.find())return null;
        int start=m.end();
        if(start>=source.length())return null;
        char first=source.charAt(start);
        if(first!='['&&first!='{')return null;
        int depth=0;char quote=0;boolean escape=false;
        for(int i=start;i<source.length()&&i-start<32_768;i++){
            char c=source.charAt(i);
            if(quote!=0){
                if(escape)escape=false;else if(c=='\\')escape=true;else if(c==quote)quote=0;
            }else if(c=='"'||c=='\'')quote=c;
            else if(c=='['||c=='{')depth++;
            else if(c==']'||c=='}'){if(--depth==0)return source.substring(start,i+1);}
        }
        return null;
    }

    // SNBT accepts a final comma in a list or compound. Gson otherwise interprets
    // a final list comma as a null element. Never modify quoted text or escapes.
    static String withoutTrailingCommas(String text){
        var out=new StringBuilder(text.length());char quote=0;boolean escape=false;
        for(int i=0;i<text.length();i++){
            char c=text.charAt(i);
            if(quote!=0){
                out.append(c);
                if(escape)escape=false;else if(c=='\\')escape=true;else if(c==quote)quote=0;
                continue;
            }
            if(c=='"'||c=='\'')quote=c;
            else if(c==','){
                int next=i+1;
                while(next<text.length()&&Character.isWhitespace(text.charAt(next)))next++;
                if(next<text.length()&&(text.charAt(next)==']'||text.charAt(next)=='}'))continue;
            }
            out.append(c);
        }
        return out.toString();
    }

    /** Source-only JSON/SNBT subset. Lists are wrapped as compound entries to match the
     * heterogeneous component lists used by Java's NBT text codec. */
    private static Object toNbt(JsonElement value){
        if(value.isJsonObject()){
            var b=NbtMap.builder();
            for(var e:value.getAsJsonObject().entrySet()){
                if(e.getValue().isJsonArray()){
                    var children=new ArrayList<NbtMap>();
                    for(var child:e.getValue().getAsJsonArray())children.add(wrap(child));
                    b.putList(e.getKey(),NbtType.COMPOUND,children);
                }else b.put(e.getKey(),toNbt(e.getValue()));
            }
            return b.build();
        }
        if(value.isJsonArray()){
            // A root component array is consumed by the shared resolver as a normal list.
            var children=new ArrayList<NbtMap>();for(var child:value.getAsJsonArray())children.add(wrap(child));
            return children;
        }
        if(value.isJsonPrimitive()){
            var p=value.getAsJsonPrimitive();
            if(p.isBoolean())return (byte)(p.getAsBoolean()?1:0);
            if(p.isNumber())return p.getAsInt();
            return p.getAsString();
        }
        throw new IllegalArgumentException("unsupported source component");
    }
    private static NbtMap wrap(JsonElement value){
        Object converted=toNbt(value);
        if(converted instanceof NbtMap map)return map;
        if(converted instanceof List<?> list){
            var children=new ArrayList<NbtMap>();for(Object child:list)children.add((NbtMap)child);
            return NbtMap.builder().putList("",NbtType.COMPOUND,children).build();
        }
        var builder=NbtMap.builder();builder.put("",converted);return builder.build();
    }
}
