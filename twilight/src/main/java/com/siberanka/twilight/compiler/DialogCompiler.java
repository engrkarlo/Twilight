/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import com.siberanka.twilight.dialog.DialogCatalog;
import com.siberanka.twilight.source.ResourceIndex;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import javax.imageio.ImageIO;

/** Extract the source bitmap cells directly, so large and offset Java glyphs are not constrained by Bedrock font pages. */
final class DialogCompiler {
    private static final int MAX_GLYPHS=4096;
    private static final long MAX_PIXELS=16_777_216;
    private static final String PREFIX="textures/twilight/dialog/";
    private DialogCompiler(){}
    static int compile(ResourceIndex resources,Map<String,byte[]> files,List<String> notices) {
        return compile(resources,files,notices,null);
    }
    static int compile(ResourceIndex resources,Map<String,byte[]> files,List<String> notices,VanillaAssetCache vanilla) {
        if(files.containsKey("ui/server_form.json")){notices.add("graphical dialogs: existing server_form override; native fallback");return 0;}
        Map<String,byte[]> staged=new LinkedHashMap<>();
        JsonObject fonts=new JsonObject();
        int count=0;long pixels=0;
        try {
            Set<String> preferred=dialogNamespaces(resources);
            List<String> paths=resources.paths().stream().filter(path->path.matches("assets/[^/]+/font/.+\\.json"))
                    .sorted(Comparator.<String>comparingInt(path->preferred.contains(path.split("/")[1])?0:1)
                            .thenComparing(Comparator.naturalOrder())).toList();
            outer: for(String path:paths){
                if(!path.matches("assets/[^/]+/font/.+\\.json")||path.startsWith("assets/minecraft/font/"))continue;
                var asset=resources.find(path).orElseThrow();
                if(asset.size()>2_000_000)continue;
                JsonObject root;
                try {root=JsonParser.parseString(asset.readUtf8()).getAsJsonObject();}
                catch(RuntimeException | IOException invalid){notices.add("dialog font ignored: "+path);continue;}
                if(!root.has("providers"))continue;
                JsonObject font=new JsonObject();
                String id=path.substring(7,path.indexOf('/',7))+":"+path.substring(path.indexOf("/font/")+6,path.length()-5);
                for(JsonElement entry:root.getAsJsonArray("providers")){
                    if(!entry.isJsonObject())continue;
                    JsonObject p=entry.getAsJsonObject();
                    if(!p.has("type"))continue;
                    String type=p.get("type").getAsString().replace("minecraft:","");
                    if(type.equals("space")){
                        for(var a:p.getAsJsonObject("advances").entrySet()){
                            if(a.getKey().codePointCount(0,a.getKey().length())!=1)continue;
                            float advance=a.getValue().getAsFloat();
                            if(!Float.isFinite(advance)||Math.abs(advance)>2048)continue;
                            String key=Integer.toString(a.getKey().codePointAt(0));
                            if(!font.has(key)){JsonObject g=new JsonObject();g.addProperty("advance",advance);font.add(key,g);}
                        }
                        continue;
                    }
                    if(!type.equals("bitmap")||!p.has("chars")||!p.has("file"))continue;
                    String[] ref=p.get("file").getAsString().split(":",2);
                    String texture=ref.length==2?"assets/"+ref[0]+"/textures/"+ref[1]:"assets/minecraft/textures/"+ref[0];
                    var imageAsset=resources.find(texture).orElse(null);
                    byte[] png;
                    if(imageAsset!=null){
                        if(imageAsset.size()>4_000_000)continue;
                        png=imageAsset.readBytes();
                    }else if(vanilla!=null&&texture.startsWith("assets/minecraft/")){
                        try{png=vanilla.readTexture(texture).orElse(null);}
                        catch(IOException failure){notices.add("dialog vanilla glyph unavailable: "+texture);continue;}
                        if(png==null||png.length>4_000_000)continue;
                    }else continue;
                    if(png.length<24||png[0]!=(byte)137||png[1]!=80||png[2]!=78||png[3]!=71)continue;
                    int iw=ByteBuffer.wrap(png).getInt(16),ih=ByteBuffer.wrap(png).getInt(20);
                    if(iw<1||ih<1||iw>2048||ih>2048)continue;
                    JsonArray rows=p.getAsJsonArray("chars");if(rows.isEmpty())continue;
                    int[] first=rows.get(0).getAsString().codePoints().toArray();
                    int columns=first.length;
                    if(!BitmapFontCompiler.hasPositiveGridCells(iw,ih,columns,rows.size()))continue;
                    if(iw%columns!=0||ih%rows.size()!=0)
                        notices.add("graphical dialog bitmap glyph grid truncates trailing pixels like Java: "+texture);
                    // Match Java's integer division in both font conversion paths.
                    int cw=iw/columns,ch=ih/rows.size(),h=p.has("height")?p.get("height").getAsInt():8;
                    int ascent=p.has("ascent")?p.get("ascent").getAsInt():h;
                    if(h<1||h>256||Math.abs((long)ascent)>512||Math.round(cw*(float)h/ch)>256)continue;
                    BufferedImage image=ImageIO.read(new ByteArrayInputStream(png));if(image==null)continue;
                    for(int row=0;row<rows.size();row++){
                        int[] cps=rows.get(row).getAsString().codePoints().toArray();if(cps.length!=columns)continue;
                        for(int col=0;col<columns;col++){
                            int cp=cps[col];String key=Integer.toString(cp);if(cp==0||font.has(key))continue;
                            int ink=0;
                            for(int x=0;x<cw;x++)for(int yy=0;yy<ch;yy++)
                                if((image.getRGB(col*cw+x,row*ch+yy)>>>24)!=0)ink=Math.max(ink,x+1);
                            if(count>=MAX_GLYPHS||pixels+(long)cw*ch>MAX_PIXELS){
                                if(!font.isEmpty())fonts.add(id,font);
                                notices.add("graphical dialog glyph budget reached; remaining fonts use native fallback");
                                break outer;
                            }
                            count++;pixels+=(long)cw*ch;
                            JsonObject g=new JsonObject();
                            g.addProperty("advance",Math.round(ink*(float)h/ch)+1);
                            if(ink>0){
                                String out=PREFIX+String.format(Locale.ROOT,"g%04d",count);
                                g.addProperty("texture",out);g.addProperty("width",Math.max(1,Math.round(cw*(float)h/ch)));
                                g.addProperty("height",h);g.addProperty("ascent",ascent);
                                staged.put(out+".png",TextureSet.png(image.getSubimage(col*cw,row*ch,cw,ch)));
                            }
                            font.add(key,g);
                        }
                    }
                }
                if(!font.isEmpty())fonts.add(id,font);
            }
            JsonObject sprites=compileSprites(resources,staged,notices);
            if(staged.isEmpty())return 0;
            JsonObject catalog=new JsonObject();catalog.addProperty("format",2);catalog.add("fonts",fonts);catalog.add("sprites",sprites);
            staged.put(DialogCatalog.PATH,BedrockPackCompiler.jsonBytes(catalog));
            staged.put("ui/server_form.json",BedrockPackCompiler.jsonBytes(DialogJsonUi.build()));
            files.putAll(staged);
            notices.add("native form dialog assets: "+count+" glyphs, "+sprites.size()+" sprite keys");
            return count;
        }catch(IOException|RuntimeException failure){
            notices.add("graphical dialogs unavailable: "+failure.getMessage()+"; keeping native forms");
            return 0;
        }
    }
    /** Copy namespaced atlas sprites used in modern dialog text components. */
    private static JsonObject compileSprites(ResourceIndex resources,Map<String,byte[]> staged,List<String> notices) throws IOException {
        JsonObject sprites=new JsonObject();
        Map<String,String> hashes=new HashMap<>();
        int count=0;long pixels=0;
        for(String path:new TreeSet<>(resources.paths())){
            if(!path.matches("assets/[^/]+/textures/(item|block|gui|font/icon)/.+\\.png"))continue;
            if(path.startsWith("assets/minecraft/"))continue;
            if(count>=4096||pixels>=8_000_000L)break;
            var asset=resources.find(path).orElseThrow();
            if(asset.size()>1_000_000||asset.size()<24)continue;
            byte[] raw=asset.readBytes();
            if(raw.length<24||raw[0]!=(byte)137||raw[1]!=80||raw[2]!=78||raw[3]!=71)continue;
            int w=ByteBuffer.wrap(raw).getInt(16),h=ByteBuffer.wrap(raw).getInt(20);
            if(w<1||h<1||w>512||h>512||pixels+(long)w*h>8_000_000L)continue;
            String id=path.substring(7,path.indexOf('/',7))+":"+path.substring(path.indexOf("/textures/")+10,path.length()-4);
            String hash;
            try{hash=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(raw));}
            catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
            String out=hashes.get(hash);
            if(out==null){
                var image=ImageIO.read(new ByteArrayInputStream(raw));if(image==null)continue;
                out=PREFIX+String.format(Locale.ROOT,"s%04d",++count);
                hashes.put(hash,out);staged.put(out+".png",TextureSet.png(image));
                pixels+=(long)w*h;
            }
            sprites.addProperty(id,out);
            if(id.contains(":gui/sprites/"))sprites.addProperty(id.replace(":gui/sprites/",":"),out);
        }
        if(count>=4096||pixels>=8_000_000L)notices.add("dialog atlas sprite budget reached; remaining sprites use text fallback");
        return sprites;
    }

    // Prioritize fonts actually referenced by datapack dialogs. Plugin-defined
    // dialogs can still use any other compiled font within the same budget.
    private static Set<String> dialogNamespaces(ResourceIndex resources) {
        Set<String> result=new HashSet<>();
        var font=java.util.regex.Pattern.compile("['\"]?font['\"]?\\s*:\\s*['\"]([a-z0-9_.-]+):");
        int files=0;long bytes=0;
        for(String path:new TreeSet<>(resources.paths())){
            if(!path.startsWith("data/")||!(path.endsWith(".mcfunction")||path.contains("/dialog/")&&path.endsWith(".json")))continue;
            if(++files>20_000||bytes>32_000_000)break;
            try{
                var asset=resources.find(path).orElseThrow();
                if(asset.size()>128_000)continue;
                bytes+=asset.size();
                String text=asset.readUtf8();
                if(!path.contains("/dialog/")&&!text.contains("dialog show"))continue;
                var m=font.matcher(text);while(m.find())result.add(m.group(1));
            }catch(IOException|RuntimeException ignored){}
        }
        return result;
    }
}
