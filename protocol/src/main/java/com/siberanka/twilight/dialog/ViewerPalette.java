/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.google.gson.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

/** Diagnostic transport v1. A count of 2..64 selects one pack-local texture.
 * The inventory slot order is a gallery, NOT the Java page's absolute geometry. */
public final class ViewerPalette {
    public static final String PATH="twilight/dialog-viewer.json";
    public static final String MARKER="[tw:viewer:v1]";
    public static final String TEXTURES="textures/twilight/dialog/viewer/";
    public static final int MAX=63, SLOTS=54;
    private final List<String> textures;
    public ViewerPalette(List<String> textures){
        if(textures.size()<2||textures.size()>MAX||new HashSet<>(textures).size()!=textures.size())
            throw new IllegalArgumentException("viewer palette size");
        for(String texture:textures)if(!texture.matches("textures/twilight/dialog/(?:g[0-9]+|ascii_[0-9]+)"))
            throw new IllegalArgumentException("viewer texture");
        this.textures=List.copyOf(textures);
    }
    public List<String> textures(){return textures;}
    /** Zero means empty. 1 is intentionally unused: Bedrock hides a single-item count. */
    public int count(String texture){int i=textures.indexOf(texture);return i<0?0:i+2;}
    public int[] frame(int phase){
        int[] result=new int[SLOTS];
        int n=Math.min(18,textures.size());
        for(int i=0;i<n;i++)result[i]=2+Math.floorMod(i+phase,textures.size());
        return result;
    }
    /** Future callers can carry complete supported draw lists without silently dropping layers. */
    public Optional<int[]> frame(List<RuntimeGlyphLayout.Draw> draws){
        if(draws.isEmpty()||draws.size()>SLOTS)return Optional.empty();
        int[] result=new int[SLOTS];
        for(int i=0;i<draws.size();i++){
            int count=count(draws.get(i).texture());
            if(count==0)return Optional.empty();
            result[i]=count;
        }
        return Optional.of(result);
    }
    public JsonObject json(){
        var root=new JsonObject();root.addProperty("format",1);
        var array=new JsonArray();textures.forEach(array::add);root.add("textures",array);return root;
    }
    public static ViewerPalette read(Path pack) throws IOException{
        if(pack==null||!Files.isRegularFile(pack))return null;
        try(var zip=new ZipFile(pack.toFile())){
            var entry=zip.getEntry(PATH);if(entry==null)return null;
            if(entry.getSize()<0||entry.getSize()>16384)throw new IOException("viewer palette size");
            try(var in=zip.getInputStream(entry)){
                byte[] bytes=in.readNBytes(16385);if(bytes.length>16384)throw new IOException("viewer palette size");
                var root=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
                if(root.get("format").getAsInt()!=1)return null;
                var list=new ArrayList<String>();
                for(var element:root.getAsJsonArray("textures"))list.add(element.getAsString());
                var palette=new ViewerPalette(list);
                for(int i=0;i<list.size();i++)
                    if(zip.getEntry(list.get(i)+".png")==null||zip.getEntry(TEXTURES+(i+2)+".png")==null)
                        throw new IOException("viewer asset missing");
                if(zip.getEntry("ui/chest_screen.json")==null)throw new IOException("viewer UI missing");
                return palette;
            }
        }catch(RuntimeException invalid){throw new IOException("invalid viewer palette",invalid);}
    }
}
