/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.google.gson.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.zip.ZipFile;

/** Immutable metrics for individual textures supplied by one resource pack.
 * Contains no player content, commands, or page combinations. */
public final class DialogGlyphCatalog {
    public static final String PATH="twilight/dialog-glyphs.json";
    private static final int MAX_BYTES=8_000_000,MAX_ENTRIES=65536,MAX_FONTS=4096;
    private final Map<String,Map<Integer,Glyph>> fonts;
    public record Glyph(float advance,String texture,int width,int height,int ascent){}
    private DialogGlyphCatalog(Map<String,Map<Integer,Glyph>> fonts){this.fonts=Map.copyOf(fonts);}
    public Glyph glyph(String font,int cp){var entries=fonts.get(font);return entries==null?null:entries.get(cp);}
    public int size(){return fonts.values().stream().mapToInt(Map::size).sum();}

    /** Also used by the offline compositor so its positions agree with runtime layout. */
    public static DialogGlyphCatalog parse(JsonObject root,Predicate<String> textureExists){
        if(root.get("format").getAsInt()!=2)throw new IllegalArgumentException("glyph catalog format");
        var raw=root.getAsJsonObject("fonts");
        if(raw.size()>MAX_FONTS)throw new IllegalArgumentException("font budget");
        Map<String,Map<Integer,Glyph>> fonts=new HashMap<>();
        int count=0;
        for(var font:raw.entrySet()){
            if(!font.getKey().matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))throw new IllegalArgumentException("font id");
            var entries=new HashMap<Integer,Glyph>();
            for(var entry:font.getValue().getAsJsonObject().entrySet()){
                if(++count>MAX_ENTRIES)throw new IllegalArgumentException("glyph budget");
                int cp=Integer.parseInt(entry.getKey());
                if(!Character.isValidCodePoint(cp)||cp==0||cp>=0xd800&&cp<=0xdfff)continue;
                var obj=entry.getValue().getAsJsonObject();
                float advance=obj.get("advance").getAsFloat();
                if(!Float.isFinite(advance)||Math.abs(advance)>2048)throw new IllegalArgumentException("glyph advance");
                if(!obj.has("texture")){entries.put(cp,new Glyph(advance,null,0,0,0));continue;}
                String texture=obj.get("texture").getAsString();
                if(!texture.matches("textures/twilight/dialog/(?:g[0-9]+|a[0-9]{4}|ascii_[0-9]+)"))
                    throw new IllegalArgumentException("glyph texture path");
                int w=obj.get("width").getAsInt(),h=obj.get("height").getAsInt(),ascent=obj.get("ascent").getAsInt();
                if(w<1||w>256||h<1||h>256||Math.abs((long)ascent)>512)
                    throw new IllegalArgumentException("glyph dimensions");
                if(!textureExists.test(texture+".png"))continue; // a missing image is not an invisible spacer
                entries.put(cp,new Glyph(advance,texture,w,h,ascent));
            }
            fonts.put(font.getKey(),Map.copyOf(entries));
        }
        return new DialogGlyphCatalog(fonts);
    }

    public static DialogGlyphCatalog read(Path pack) throws IOException {
        if(pack==null||!Files.isRegularFile(pack))return null;
        try(var zip=new ZipFile(pack.toFile())){
            var entry=zip.getEntry(PATH);
            if(entry==null)return null;
            if(entry.getSize()<0||entry.getSize()>MAX_BYTES)throw new IOException("glyph catalog size");
            try(var in=zip.getInputStream(entry)){
                byte[] bytes=in.readNBytes(MAX_BYTES+1);
                if(bytes.length>MAX_BYTES)throw new IOException("glyph catalog size");
                return parse(JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject(),
                        name->{var asset=zip.getEntry(name);return asset!=null&&!asset.isDirectory();});
            }
        }catch(RuntimeException invalid){throw new IOException("invalid glyph catalog",invalid);}
    }
}
