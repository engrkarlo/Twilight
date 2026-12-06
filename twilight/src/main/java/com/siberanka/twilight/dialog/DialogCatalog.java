/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.google.gson.*;
import com.siberanka.twilight.text.TextLayoutTable;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import java.util.zip.ZipFile;

/** Immutable resources of exactly the pack offered to a Bedrock session. */
public final class DialogCatalog {
    public static final String PATH="twilight/dialog-glyphs.json";
    private final Map<String,Map<Integer,DialogScene.Glyph>> fonts;
    private final Map<String,Map<String,String>> locales;
    private final TextLayoutTable metrics;
    private final Set<String> dialogBooks;
    private final Map<String,String> sprites;
    private DialogCatalog(Map<String,Map<Integer,DialogScene.Glyph>> fonts,Map<String,Map<String,String>> locales,TextLayoutTable metrics,Set<String> dialogBooks,Map<String,String> sprites){
        this.fonts=fonts;this.locales=locales;this.metrics=metrics;this.dialogBooks=dialogBooks;this.sprites=sprites;
    }
    public boolean dialogBook(String identifier){return identifier!=null&&dialogBooks.contains(identifier);}
    private static Set<String> dialogBooks(JsonObject mappings){
        if(mappings==null||!mappings.has("items"))return Set.of();
        JsonElement books=mappings.getAsJsonObject("items").get("minecraft:written_book");
        if(books==null||!books.isJsonArray())return Set.of();
        Set<String> result=new HashSet<>();
        for(var value:books.getAsJsonArray()){
            if(!value.isJsonObject())continue;
            var definition=value.getAsJsonObject();
            var components=definition.get("components");
            var id=definition.get("bedrock_identifier");
            if(id!=null&&id.isJsonPrimitive()&&components!=null&&components.isJsonObject()
                    &&components.getAsJsonObject().has("!minecraft:written_book_content")
                    &&!components.getAsJsonObject().has("minecraft:written_book_content"))
                {
                    result.add(id.getAsString());
                    var model=definition.get("model");
                    if(model!=null&&model.isJsonPrimitive())result.add(model.getAsString());
                }
        }
        return Set.copyOf(result);
    }
    public static DialogCatalog read(Path path) throws IOException{
        try(ZipFile zip=new ZipFile(path.toFile())){
            JsonObject catalog=read(zip,PATH,2_000_000);
            if(catalog==null||catalog.get("format").getAsInt()!=2||zip.getEntry("ui/server_form.json")==null)return null;
            Map<String,Map<Integer,DialogScene.Glyph>> fonts=new HashMap<>();int count=0;
            for(var f:catalog.getAsJsonObject("fonts").entrySet()){
                Map<Integer,DialogScene.Glyph> glyphs=new HashMap<>();
                for(var e:f.getValue().getAsJsonObject().entrySet()){
                    if(++count>16384)throw new IOException("too many dialog glyphs");
                    JsonObject g=e.getValue().getAsJsonObject();
                    String texture=g.has("texture")?g.get("texture").getAsString():null;
                    if(texture!=null&&(!texture.matches("textures/twilight/dialog/g[0-9]{4}")||zip.getEntry(texture+".png")==null))
                        throw new IOException("invalid dialog texture");
                    glyphs.put(Integer.parseInt(e.getKey()),new DialogScene.Glyph(texture,
                            texture==null?0:g.get("width").getAsInt(),texture==null?0:g.get("height").getAsInt(),
                            texture==null?0:g.get("ascent").getAsInt(),g.get("advance").getAsFloat()));
                }
                fonts.put(f.getKey(),Map.copyOf(glyphs));
            }
            Map<String,Map<String,String>> locales=new HashMap<>();long total=0;
            for(var entries=zip.entries();entries.hasMoreElements();){
                var e=entries.nextElement();String name=e.getName();
                if(!name.matches("twilight/lang/[a-z0-9_]+\\.json"))continue;
                if(e.getSize()<0||(total+=e.getSize())>16_000_000)break;
                JsonObject j=read(zip,name,2_000_000);if(j==null)continue;
                Map<String,String> strings=new HashMap<>();
                for(var v:j.entrySet())if(v.getValue().isJsonPrimitive())strings.put(v.getKey(),v.getValue().getAsString());
                locales.put(name.substring("twilight/lang/".length(),name.length()-5),Map.copyOf(strings));
            }
            Map<String,String> sprites=new HashMap<>();
            if(catalog.has("sprites"))for(var e:catalog.getAsJsonObject("sprites").entrySet()){
                String texture=e.getValue().getAsString();
                if(sprites.size()>=8192||!texture.matches("textures/twilight/dialog/s[0-9]{4}")||zip.getEntry(texture+".png")==null)
                    throw new IOException("invalid dialog atlas sprite");
                sprites.put(e.getKey(),texture);
            }
            JsonObject layout=read(zip,TextLayoutTable.PATH,32_000_000);
            return new DialogCatalog(Map.copyOf(fonts),Map.copyOf(locales),layout==null?null:TextLayoutTable.fromJson(layout),
                    dialogBooks(read(zip,"twilight/geyser_item_mappings.json",16_000_000)),Map.copyOf(sprites));
        }catch(RuntimeException failure){throw new IOException("invalid graphical dialog catalog",failure);}
    }
    private static JsonObject read(ZipFile zip,String name,int max) throws IOException{
        var e=zip.getEntry(name);if(e==null)return null;
        if(e.getSize()<0||e.getSize()>max)throw new IOException("oversized dialog resource "+name);
        try(var in=zip.getInputStream(e)){
            byte[] b=in.readNBytes(max+1);if(b.length>max)throw new IOException("oversized dialog resource "+name);
            return JsonParser.parseString(new String(b,StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
    public DialogScene scene(String locale,Function<String,String> vanilla){
        Map<String,String> english=locales.getOrDefault("en_us",Map.of());
        Map<String,String> selected=locales.getOrDefault(locale==null?"en_us":locale.toLowerCase(Locale.ROOT),Map.of());
        return new DialogScene(fonts,metrics,k->{
            String value=selected.get(k);if(value==null)value=english.get(k);return value==null?vanilla.apply(k):value;
        },sprites);
    }
}
