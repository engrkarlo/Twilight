/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Deduplicate private generated PNGs referenced by item/attachable declarations, never vanilla or font paths. */
final class PackTextureOptimizer {
    private PackTextureOptimizer() {}
    record Stats(int removed,long bytesSaved,long rgbaBefore,long rgbaAfter,List<String> largeTextures) {
        JsonObject json(){
            JsonObject j=new JsonObject();
            j.addProperty("duplicate_textures_removed",removed);j.addProperty("png_bytes_saved",bytesSaved);
            j.addProperty("estimated_rgba_bytes_before",rgbaBefore);j.addProperty("estimated_rgba_bytes_after",rgbaAfter);
            j.add("large_textures",new Gson().toJsonTree(largeTextures));
            return j;
        }
    }
    private static boolean eligible(String p){
        return p.endsWith(".png") && p.startsWith("textures/twilight/");
    }
    static Stats optimize(Map<String,byte[]> files) {
        long before=rgba(files),saved=0;
        Map<String,String> aliases=new TreeMap<>();
        Map<Integer,List<String>> seen=new HashMap<>();
        for(String p:new TreeSet<>(files.keySet())) {
            if(!eligible(p)) continue;
            byte[] data=files.get(p);
            List<String> group=seen.computeIfAbsent(Arrays.hashCode(data),k->new ArrayList<>());
            String same=group.stream().filter(q->Arrays.equals(files.get(q),data)).findFirst().orElse(null);
            if(same==null) group.add(p);
            else aliases.put(p.substring(0,p.length()-4),same.substring(0,same.length()-4));
        }
        // Rewrite only the fields generated as path references in the client
        // texture declarations. Never rewrite Molang, mappings or runtime IDs.
        Set<String> referenced=new HashSet<>();
        if(!aliases.isEmpty()) for(var entry:files.entrySet()) {
            String path=entry.getKey();
            if(!(path.startsWith("attachables/") || path.equals("textures/item_texture.json")
                    || path.equals("textures/terrain_texture.json"))) continue;
            if(!path.endsWith(".json")) continue;
            JsonElement root;
            try{root=JsonParser.parseString(new String(entry.getValue(),StandardCharsets.UTF_8));}
            catch(RuntimeException invalid){continue;}
            if(rewrite(root,aliases,referenced)) entry.setValue(BedrockPackCompiler.jsonBytes(root));
        }
        // Check all other files for remaining textual references. A conservative
        // byte/string search keeps anything used by a nonstandard resource.
        Set<String> keep=new HashSet<>();
        if(!referenced.isEmpty()) for(var entry:files.entrySet()) {
            if(entry.getKey().endsWith(".png") || entry.getKey().endsWith(".ogg") || entry.getKey().endsWith(".tga")) continue;
            String body=new String(entry.getValue(),StandardCharsets.UTF_8);
            // The paths in generated JSON are ASCII. Scan path tokens once, rather than
            // scanning every file once per duplicate; keep prefix matches conservatively.
            var matcher=java.util.regex.Pattern.compile("textures/twilight/[a-zA-Z0-9_./-]+").matcher(body);
            while(matcher.find()) {
                String path=matcher.group();
                if(path.endsWith(".png")) path=path.substring(0,path.length()-4);
                if(referenced.contains(path)) keep.add(path);
            }
        }
        int count=0;
        for(String alias:referenced) if(!keep.contains(alias)){
            byte[] removed=files.remove(alias+".png");
            if(removed!=null){count++;saved+=removed.length;}
        }
        List<String> large=new ArrayList<>();
        for(String p:new TreeSet<>(files.keySet())) {
            long size=rgba(files.get(p),p);
            if(size>=64L*1024*1024) large.add(p+" ("+size+" estimated RGBA bytes)");
        }
        return new Stats(count,saved,before,rgba(files),List.copyOf(large));
    }
    private static boolean rewrite(JsonElement node,Map<String,String> aliases,Set<String> referenced){
        boolean changed=false;
        if(node instanceof JsonObject obj) {
            for(var e:obj.entrySet()){
                JsonElement value=e.getValue();
                if(value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && aliases.containsKey(value.getAsString())){
                    String alias=value.getAsString();referenced.add(alias);e.setValue(new JsonPrimitive(aliases.get(alias)));changed=true;
                } else changed|=rewrite(value,aliases,referenced);
            }
        } else if(node instanceof JsonArray array) for(int i=0;i<array.size();i++){
            JsonElement value=array.get(i);
            if(value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && aliases.containsKey(value.getAsString())){
                String alias=value.getAsString();referenced.add(alias);array.set(i,new JsonPrimitive(aliases.get(alias)));changed=true;
            } else changed|=rewrite(value,aliases,referenced);
        }
        return changed;
    }
    static void checkBudget(Stats stats, long maxMiB) throws java.io.IOException {
        if (maxMiB > 0 && stats.rgbaAfter() / (1024.0 * 1024.0) > maxMiB) {
            throw new java.io.IOException("Estimated decoded PNG texture memory exceeds generation.max-decoded-texture-mib ("
                    + stats.rgbaAfter() / (1024 * 1024) + " MiB > " + maxMiB + " MiB). Largest textures: " + stats.largeTextures());
        }
    }
    private static long rgba(Map<String,byte[]> files){long sum=0;for(var e:files.entrySet())sum+=rgba(e.getValue(),e.getKey());return sum;}
    private static long rgba(byte[] data,String path){
        if(!path.endsWith(".png")||data.length<24 || data[0]!=(byte)137 || data[1]!=80 || data[2]!=78 || data[3]!=71)return 0;
        ByteBuffer buffer=ByteBuffer.wrap(data);
        int w=buffer.getInt(16),h=buffer.getInt(20);
        return w>0&&h>0&&w<=32768&&h<=32768?4L*w*h:0;
    }
}
