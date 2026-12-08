/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import com.siberanka.twilight.dialog.GraphicalBody;
import com.siberanka.twilight.dialog.DialogGlyphCatalog;
import com.siberanka.twilight.dialog.RuntimeGlyphLayout;
import com.siberanka.twilight.source.ResourceIndex;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/** Precompose bounded bitmap-only body scenes. No per-datapack rules or runtime image downloads. */
final class GraphicalBodyCompiler {
    private static final int LIMIT=384, MAX_DIM=512;
    private static final long MAX_PIXELS=6_000_000;
    private record Scene(String key,int width,int height,byte[] png) {}
    private GraphicalBodyCompiler(){}

    static int install(ResourceIndex resources,Map<String,byte[]> files,List<String> notices) throws IOException {
        return install(resources,files,notices,null);
    }

    static int install(ResourceIndex resources,Map<String,byte[]> files,List<String> notices,
                       VanillaAssetCache vanilla) throws IOException {
        return install(resources,files,notices,vanilla,false);
    }
    static int install(ResourceIndex resources,Map<String,byte[]> files,List<String> notices,
                       VanillaAssetCache vanilla,boolean hitTargets) throws IOException {
        byte[] data=files.get(DialogCompiler.CATALOG_PATH), uiBytes=files.get(NormalDialogUi.PATH);
        if(data==null||uiBytes==null)return 0;
        var catalogJson=JsonParser.parseString(new String(data,StandardCharsets.UTF_8)).getAsJsonObject();
        var fonts=catalogJson.getAsJsonObject("fonts");
        var ui=JsonParser.parseString(new String(uiBytes,StandardCharsets.UTF_8)).getAsJsonObject();
        var candidates=new ArrayList<List<GraphicalBody.Run>>();
        // Prefer full-sized artwork first, then smaller bitmap glyphs. Limit scan and output.
        var singles=new ArrayList<List<GraphicalBody.Run>>();
        for(var font:fonts.entrySet()){
            if(font.getKey().equals("minecraft:default"))continue;
            for(var entry:font.getValue().getAsJsonObject().entrySet()){
                var glyph=entry.getValue().getAsJsonObject();
                if(!glyph.has("texture"))continue;
                int cp=Integer.parseInt(entry.getKey());
                if(!Character.isValidCodePoint(cp)||cp==0||cp=='\n'||cp=='\r')continue;
                var run=List.of(new GraphicalBody.Run(font.getKey(),Character.toString(cp)));
                if(glyph.get("height").getAsInt()>=24)candidates.add(run);else singles.add(run);
            }
        }
        // Static pack translations can compose many bitmap glyphs and negative advances.
        // Argument-dependent scenes are not guessed or expanded combinatorially.
        int scanned=0;
        var translations=new LinkedHashMap<String,String>();
        // Compile literal/finite macro bodies before the small generic glyph candidates.
        // Preserve the large individual glyphs used by the accepted 3A test.
        var language=files.get("twilight/lang/en_us.json");
        if(language!=null){
            var root=JsonParser.parseString(new String(language,StandardCharsets.UTF_8)).getAsJsonObject();
            for(var entry:root.entrySet())if(entry.getValue().isJsonPrimitive())
                translations.put(entry.getKey(),entry.getValue().getAsString());
        }
        for(String path:new TreeSet<>(resources.paths())){
            if(!path.matches("assets/[^/]+/lang/en_us\\.json")||++scanned>128)continue;
            var asset=resources.find(path).orElseThrow();
            if(asset.size()>2_000_000)continue;
            String ns=path.split("/")[1]+":";
            try{
                var lang=JsonParser.parseString(asset.readUtf8()).getAsJsonObject();
                for(var entry:lang.entrySet())if(entry.getValue().isJsonPrimitive())
                    translations.putIfAbsent(entry.getKey(),entry.getValue().getAsString());
                for(var font:fonts.entrySet()){
                    if(!font.getKey().startsWith(ns))continue;
                    for(var entry:lang.entrySet()){
                        if(candidates.size()>=4096)break;
                        if(!entry.getValue().isJsonPrimitive()||!entry.getValue().getAsJsonPrimitive().isString())continue;
                        String text=entry.getValue().getAsString();
                        if(text.isEmpty()||text.length()>2048||text.indexOf('%')>=0||text.indexOf('\u00a7')>=0)continue;
                        candidates.add(List.of(new GraphicalBody.Run(font.getKey(),text)));
                    }
                }
            }catch(RuntimeException ignored){notices.add("dialog scene language ignored: "+path);}
        }
        // Add the actual Java ASCII font only after generic candidate generation.
        // It is used for mixed compositions, not for hundreds of ordinary-text scenes.
        try { addDefaultAscii(resources,vanilla,fonts,files); }
        catch(IOException|RuntimeException failure){notices.add("dialog default ASCII unavailable: "+failure.getMessage());}
        // Persist the same metrics used by the static fallback for the runtime viewer.
        files.put(DialogGlyphCatalog.PATH,BedrockPackCompiler.jsonBytes(catalogJson));
        var glyphCatalog=DialogGlyphCatalog.parse(catalogJson,files::containsKey);
        var pageFiles=new LinkedHashMap<>(files);
        try {
            DialogPageAssets.install(resources,fonts,translations,pageFiles,notices,hitTargets);
            if(pageFiles.containsKey(DialogPageLayout.PATH))files.putAll(pageFiles);
        } catch(IOException|RuntimeException failure) {
            notices.add("live dialog pages unavailable: "+failure.getMessage());
        }
        var sourceCandidates=DialogSceneSources.collect(resources,translations,notices);
        candidates.addAll(0,sourceCandidates);
        candidates.addAll(singles);
        Map<String,Scene> scenes=new LinkedHashMap<>();
        long pixels=0,sourcePixels=0;
        int sourceCount=0;
        var sourceKeys=new HashSet<String>();
        for(var run:sourceCandidates)sourceKeys.add(GraphicalBody.key(run));
        for(var runs:candidates){
            if(scenes.size()>=LIMIT||pixels>=MAX_PIXELS)break;
            String key=GraphicalBody.key(runs);
            if(scenes.containsKey(key))continue;
            boolean source=sourceKeys.contains(key);
            if(source && (sourceCount>=64||sourcePixels>=2_500_000))continue;
            Scene scene=compose(key,runs,glyphCatalog,files);
            if(scene==null||pixels+(long)scene.width*scene.height>MAX_PIXELS)continue;
            long area=(long)scene.width*scene.height;
            if(source && sourcePixels+area>2_500_000)continue;
            pixels+=area;
            if(source){sourcePixels+=area;sourceCount++;}
            scenes.put(key,scene);
        }
        if(scenes.isEmpty())return 0;
        var body=new JsonObject();body.addProperty("type","panel");
        body.add("size",JsonParser.parseString("[\"100%\",168]"));
        var controls=new JsonArray();
        // One fixed-height canvas; all candidates occupy the same space and only the matching
        // image is visible. No stack of hundreds of hidden panels and no change to R4 pages.
        var keys=new JsonArray();
        for(Scene scene:scenes.values()){
            String marker=GraphicalBody.PREFIX+scene.key+"]";
            String texture=sceneTexture(scene.key);
            files.put(texture+".png",scene.png);
            keys.add(scene.key);
            double scale=Math.min(1,Math.min(248.0/scene.width,168.0/scene.height));
            int w=Math.max(1,(int)Math.round(scene.width*scale)),h=Math.max(1,(int)Math.round(scene.height*scale));
            var panel=new JsonObject();panel.addProperty("type","panel");
            panel.add("size",JsonParser.parseString("[\"100%\",168]"));
            panel.add("bindings",visibility("(not ((#form_text - '"+marker+"') = #form_text))"));
            var image=JsonParser.parseString("""
                {"picture":{"type":"image","anchor_from":"center","anchor_to":"center","keep_ratio":false,
                "alpha":1,"size":[%d,%d],"texture":"%s"}}
                """.formatted(w,h,texture));
            var children=new JsonArray();children.add(image);panel.add("controls",children);
            var wrapper=new JsonObject();wrapper.add("scene_"+scene.key,panel);controls.add(wrapper);
        }
        body.add("controls",controls);
        // Clone a dedicated art route rather than changing any of the accepted R4 routes.
        // The title's versioned marker selects exactly one route in the existing factory.
        for(String name:new ArrayList<>(ui.keySet())){
            if(!name.matches("tw_(grid|exit|footer)_[1-4](_locked)?"))continue;
            String art="tw_art_"+name.substring(3);
            var route=JsonParser.parseString(ui.getAsJsonObject(name).toString()
                    .replace("[tw:dialog:v2:","[tw:dialog:v2:art_")
                    .replace("server_form."+name+"_page","server_form."+art+"_page")).getAsJsonObject();
            var page=ui.getAsJsonObject(name+"_page").deepCopy();
            var wrapper=new JsonObject();wrapper.add("body_wrap@server_form.tw_graphic_body",new JsonObject());
            page.getAsJsonArray("controls").set(0,wrapper);
            ui.add(art,route);ui.add(art+"_page",page);
            var reference=new JsonObject();reference.add("route_"+art+"@server_form."+art,new JsonObject());
            ui.getAsJsonObject("tw_simple").getAsJsonArray("controls").add(reference);
        }
        ui.add("tw_graphic_body",body);
        var catalog=new JsonObject();catalog.addProperty("format",1);catalog.add("keys",keys);
        files.put(GraphicalBody.PATH,BedrockPackCompiler.jsonBytes(catalog));
        files.put(NormalDialogUi.PATH,BedrockPackCompiler.jsonBytes(ui));
        notices.add("experimental bitmap dialog scenes: "+scenes.size()+" ("+sourceCount+" source-derived)");
        return scenes.size();
    }
    /** Full 256-bit identity in lowercase base32, not a truncated hash.
     * 20 + 52 + 4 = 76 characters including the extension. */
    static String sceneTexture(String key){
        byte[] digest=HexFormat.of().parseHex(key);
        if(digest.length!=32)throw new IllegalArgumentException("scene identity");
        String alphabet="abcdefghijklmnopqrstuvwxyz234567";
        StringBuilder encoded=new StringBuilder(52);
        int bits=0,buffer=0;
        for(byte value:digest){
            buffer=(buffer<<8)|(value&255);
            bits+=8;
            while(bits>=5){bits-=5;encoded.append(alphabet.charAt((buffer>>>bits)&31));}
        }
        if(bits>0)encoded.append(alphabet.charAt((buffer<<(5-bits))&31));
        return "textures/twilight/d/"+encoded;
    }
    // Minecraft's bitmap provider uses the ASCII codepoint as its 16x16 cell index.
    // Restrict this initial default-font support to printable ASCII, not Unihex or arbitrary overrides.
    private static void addDefaultAscii(ResourceIndex resources,VanillaAssetCache vanilla,
                                        JsonObject fonts,Map<String,byte[]> files) throws IOException{
        String path="assets/minecraft/textures/font/ascii.png";
        var asset=resources.find(path).orElse(null);
        byte[] png=asset!=null && asset.size()<=1_000_000 ? asset.readBytes()
                : vanilla!=null?vanilla.readTexture(path).orElse(null):null;
        if(png==null||png.length<24||png.length>1_000_000)return;
        var header=java.nio.ByteBuffer.wrap(png);
        int width=header.getInt(16),height=header.getInt(20);
        if(width<16||height<16||width>1024||height>1024||width%16!=0||height%16!=0)return;
        var image=ImageIO.read(new ByteArrayInputStream(png));if(image==null)return;
        int cw=width/16,ch=height/16;
        var font=fonts.has("minecraft:default")?fonts.getAsJsonObject("minecraft:default"):new JsonObject();
        for(int cp=32;cp<=126;cp++){
            if(font.has(Integer.toString(cp)))continue;
            var glyph=new JsonObject();
            int x=(cp%16)*cw,y=(cp/16)*ch,ink=0;
            for(int i=0;i<cw;i++)for(int j=0;j<ch;j++)
                if((image.getRGB(x+i,y+j)>>>24)!=0)ink=Math.max(ink,i+1);
            glyph.addProperty("advance",cp==32?4:Math.round(ink*8f/ch)+1);
            if(cp!=32&&ink>0){
                String texture="textures/twilight/dialog/ascii_"+cp;
                glyph.addProperty("texture",texture);glyph.addProperty("width",Math.max(1,Math.round(cw*8f/ch)));
                glyph.addProperty("height",8);glyph.addProperty("ascent",7);
                files.put(texture+".png",TextureSet.png(image.getSubimage(x,y,cw,ch)));
            }else if(cp!=32)continue;
            font.add(Integer.toString(cp),glyph);
        }
        fonts.add("minecraft:default",font);
    }

    static BufferedImage tint(BufferedImage source,int rgb){
        if(rgb==0xffffff)return source;
        var out=new BufferedImage(source.getWidth(),source.getHeight(),BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<source.getHeight();y++)for(int x=0;x<source.getWidth();x++){
            int p=source.getRGB(x,y);
            int r=(p>>16&255)*(rgb>>16&255)/255,g=(p>>8&255)*(rgb>>8&255)/255,b=(p&255)*(rgb&255)/255;
            out.setRGB(x,y,(p&0xff000000)|(r<<16)|(g<<8)|b);
        }
        return out;
    }

    private static JsonArray visibility(String expression){
        return JsonParser.parseString("""
            [{"binding_name":"#form_text"},{"binding_type":"view","source_property_name":"%s","target_property_name":"#visible"}]
            """.formatted(expression)).getAsJsonArray();
    }

    /** Coordinates in Java logical units; negative advances move the pen, not the canvas. */
    private static Scene compose(String key,List<GraphicalBody.Run> runs,DialogGlyphCatalog catalog,Map<String,byte[]> files) throws IOException {
        var resolved=RuntimeGlyphLayout.layout(runs,catalog,MAX_DIM,128);
        if(!resolved.supported())return null;
        var layout=resolved.layout();
        int w=layout.width(),h=layout.height();
        var result=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        var graphics=result.createGraphics();
        try{
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            for(var draw:layout.draws()){
                byte[] data=files.get(draw.texture()+".png");if(data==null)return null;
                var source=ImageIO.read(new ByteArrayInputStream(data));if(source==null)return null;
                graphics.drawImage(tint(source,draw.rgb()),draw.x()-layout.minX(),draw.y()-layout.minY(),draw.width(),draw.height(),null);
            }
        }finally{graphics.dispose();}
        return new Scene(key,w,h,TextureSet.png(result));
    }
}
