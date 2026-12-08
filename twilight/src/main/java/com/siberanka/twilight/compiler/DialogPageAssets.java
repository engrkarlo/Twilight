/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.JsonObject;
import com.siberanka.twilight.source.ResourceIndex;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

final class DialogPageAssets {
    private static final Pattern COLOR = Pattern.compile("['\"]?color['\"]?\\s*:\\s*['\"]#([a-fA-F0-9]{6})['\"]");
    private DialogPageAssets() {}

    static void install(ResourceIndex resources, JsonObject fonts, Map<String,String> translations,
                        Map<String,byte[]> files, List<String> notices) throws IOException {
        install(resources,fonts,translations,files,notices,false);
    }
    static void install(ResourceIndex resources, JsonObject fonts, Map<String,String> translations,
                        Map<String,byte[]> files, List<String> notices,boolean hitTargets) throws IOException {
        var colors=new LinkedHashSet<Integer>();
        long bytes=0;
        for (String path : new TreeSet<>(resources.paths())) {
            if (!path.startsWith("data/") || !(path.endsWith(".mcfunction") || path.contains("/dialog/"))) continue;
            var asset=resources.find(path).orElseThrow();
            if (asset.size()>128_000 || (bytes+=asset.size())>32_000_000) continue;
            String source=asset.readUtf8();
            if(path.endsWith(".mcfunction") && !source.contains("dialog show "))continue;
            var matcher=COLOR.matcher(source);
            while (colors.size()<16 && matcher.find()) colors.add(Integer.parseInt(matcher.group(1),16));
        }
        colors.remove(0xffffff);
        var catalog=fonts.deepCopy();
        {
            var font=catalog.has("minecraft:default")?catalog.getAsJsonObject("minecraft:default"):new JsonObject();
            var characters=new TreeSet<Integer>();
            for(int cp=32;cp<=126;cp++)characters.add(cp);
            // Localized recipe names can use accented Latin characters outside Java's ASCII cells.
            for(String value:translations.values())value.codePoints().filter(cp->cp>=160 && cp<=0x024f)
                    .forEach(characters::add);
            // LanguageCompiler already merged the effective pack layers. Include bounded
            // Latin coverage from all deployed locales, rather than only English.
            for(var entry:files.entrySet()){
                if(!entry.getKey().matches("twilight/lang/[a-z]{2,3}_[a-z0-9]{2,4}\\.json")||entry.getValue().length>2*1024*1024)continue;
                try{
                    var strings=com.google.gson.JsonParser.parseString(new String(entry.getValue(),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                    for(var value:strings.entrySet())if(value.getValue().isJsonPrimitive()&&value.getValue().getAsJsonPrimitive().isString())
                        value.getValue().getAsString().codePoints().filter(cp->cp>=160&&cp<=0x024f).forEach(characters::add);
                }catch(RuntimeException malformed){/* Optional language data. */}
            }
            for(int cp:characters){
                if(font.has(Integer.toString(cp)))continue;
                var cell=new java.awt.image.BufferedImage(10,10,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                var g=cell.createGraphics();
                int width;
                try {
                    g.setFont(new java.awt.Font(java.awt.Font.DIALOG,java.awt.Font.PLAIN,9));
                    g.setColor(java.awt.Color.WHITE);
                    width=Math.max(1,g.getFontMetrics().charWidth(cp));
                    g.drawString(Character.toString(cp),0,8);
                } finally {g.dispose();}
                var glyph=new JsonObject();glyph.addProperty("advance",cp==32?4:width);
                if(!Character.isSpaceChar(cp)){
                    String texture="textures/twilight/dialog/a"+String.format(Locale.ROOT,"%04d",cp);
                    files.put(texture+".png",TextureSet.png(cell));
                    glyph.addProperty("texture",texture);glyph.addProperty("width",10);
                    glyph.addProperty("height",10);glyph.addProperty("ascent",8);
                }
                font.add(Integer.toString(cp),glyph);
            }
            catalog.add("minecraft:default",font);

        }
        var ascii=catalog.getAsJsonObject("minecraft:default");
        for(var entry:ascii.entrySet()){
            var glyph=entry.getValue().getAsJsonObject();
            if(!glyph.has("texture"))continue;
            String texture=glyph.get("texture").getAsString();
            if(!texture.contains("/ascii_"))continue;
            String alias=String.format(Locale.ROOT,"textures/twilight/dialog/a%04d",Integer.parseInt(entry.getKey()));
            files.put(alias+".png",files.get(texture+".png"));
            glyph.addProperty("texture",alias);
        }
        int variants=installTintVariants(catalog,colors,files);
        var root=new JsonObject();
        root.add("fonts",catalog);
        if(hitTargets)root.addProperty("hit_targets",1);
        var lang=new JsonObject();
        translations.forEach(lang::addProperty);
        root.add("language",lang);
        byte[] data=BedrockPackCompiler.jsonBytes(root);
        if(data.length>8*1024*1024) { notices.add("live dialog page catalog exceeds 8 MiB"); return; }
        files.put(DialogPageLayout.PATH,data);
        DialogPageUi.install(files,hitTargets);
        notices.add("live dialog pages: "+catalog.size()+" fonts, "+variants+" tinted cells");
    }

    // Identical source pixels with the same tint can be shared by every font
    // provider. Count actual PNG allocations rather than references.
    static int installTintVariants(JsonObject catalog, Set<Integer> colors, Map<String,byte[]> files) throws IOException {
        record Tint(String sourceHash,int color) {}
        var shared=new HashMap<Tint,String>();
        int variants=0;
        long pixels=0;
        // Tint printable font cells first. Source packs often have thousands of full-colour item icons.
        for (boolean printable : List.of(true,false)) {
            for (var font : catalog.entrySet()) for (var entry : font.getValue().getAsJsonObject().entrySet()) {
                int cp=Integer.parseInt(entry.getKey());
                var glyph=entry.getValue().getAsJsonObject();
                if ((cp>=32 && cp<=0x024f)!=printable || !glyph.has("texture") || colors.isEmpty()) continue;
                String texture=glyph.get("texture").getAsString();
                byte[] png=files.get(texture+".png");
                if (png==null) continue;
                String hash=sha256(png);
                java.awt.image.BufferedImage source=null;
                for (int color : colors) {
                    var key=new Tint(hash,color);
                    String name=shared.get(key);
                    if(name==null){
                        if(variants>=4096 || pixels>=4_000_000)continue;
                        if(source==null)source=ImageIO.read(new ByteArrayInputStream(png));
                        if(source==null)break;
                        long area=(long)source.getWidth()*source.getHeight();
                        if(pixels+area>4_000_000)continue;
                        name=String.format(Locale.ROOT,"textures/twilight/dialog/t%04d",++variants);
                        files.put(name+".png",TextureSet.png(GraphicalBodyCompiler.tint(source,color)));
                        shared.put(key,name);
                        pixels+=area;
                    }
                    glyph.addProperty(Integer.toHexString(color),name);
                }
            }
        }
        return variants;
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch(java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
