/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import com.siberanka.twilight.config.TwilightConfig;
import com.siberanka.twilight.source.ContentSource;
import com.siberanka.twilight.source.ResourceIndex;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DialogAssetTest {
    @Test void sceneTexturePathsKeepAllHashBitsAndStayBelow80(){
        String zero="0".repeat(64);
        assertEquals("textures/twilight/d/"+"a".repeat(52),GraphicalBodyCompiler.sceneTexture(zero));
        assertEquals(76,(GraphicalBodyCompiler.sceneTexture(zero)+".png").length());
        assertNotEquals(GraphicalBodyCompiler.sceneTexture(zero),
                GraphicalBodyCompiler.sceneTexture("0".repeat(63)+"1"));
        assertTrue(GraphicalBodyCompiler.sceneTexture("f".repeat(64)).endsWith("7".repeat(51)+"q"));
    }
    @TempDir Path root;
    @Test void glyphsAreExtractedWithoutInstallingFormOverride() throws Exception {
        Path source=root.resolve("source"),font=source.resolve("assets/demo/font/book.json"),
                texture=source.resolve("assets/demo/textures/book.png");
        Files.createDirectories(font.getParent());Files.createDirectories(texture.getParent());
        Files.writeString(font,"""
            {"providers":[{"type":"bitmap","file":"demo:book.png","height":16,"ascent":-2,"chars":["A"]},
             {"type":"space","advances":{"B":-17}}]}
            """);
        BufferedImage image=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        image.setRGB(15,15,0xffff0000);ImageIO.write(image,"png",texture.toFile());
        var config=new TwilightConfig(false,true,false,true,40,100,10_000_000,10_000,true,true,List.of(),"auto",false,false,3);
        Map<String,byte[]> files=new LinkedHashMap<>();List<String> notices=new ArrayList<>();
        try(var index=ResourceIndex.build(List.of(new ContentSource("test",ContentSource.Kind.RESOURCE_PACK,source,1)),config)){
            assertEquals(1,DialogCompiler.compile(index,files,notices));
        }
        assertTrue(files.containsKey("textures/twilight/dialog/g0001.png"));
        assertFalse(files.containsKey("ui/server_form.json"));
        assertTrue(files.containsKey(DialogCompiler.CATALOG_PATH));
        var glyphs=JsonParser.parseString(new String(files.get(DialogCompiler.CATALOG_PATH),java.nio.charset.StandardCharsets.UTF_8))
            .getAsJsonObject().getAsJsonObject("fonts").getAsJsonObject("demo:book");
        assertEquals(-17,glyphs.getAsJsonObject("66").get("advance").getAsInt());
    }
    @Test void referencedFontsKeepProviderPrecedenceAndShareIdenticalGlyphPixels() throws Exception {
        Path source=root.resolve("font-graph"),low=root.resolve("font-graph-low");
        Path base=source.resolve("assets/demo/font/base.json"),alias=source.resolve("assets/demo/font/alias.json"),
                cycle=source.resolve("assets/demo/font/cycle.json"),texture=source.resolve("assets/demo/textures/book.png"),
                lowBase=low.resolve("assets/demo/font/base.json");
        for(Path path:List.of(base,alias,cycle,texture,lowBase))Files.createDirectories(path.getParent());
        Files.writeString(base,"""
            {"providers":[{"type":"bitmap","file":"demo:book.png","chars":["A"],"height":8,"ascent":7}]}
            """);
        Files.writeString(lowBase,"""
            {"providers":[{"type":"space","advances":{"A":-9,"Z":-3}}]}
            """);
        Files.writeString(alias,"""
            {"providers":[{"type":"space","advances":{"Z":-5}},
                {"type":"reference","id":"demo:base"},{"type":"reference","id":"demo:cycle"}]}
            """);
        Files.writeString(cycle,"""
            {"providers":[{"type":"reference","id":"demo:alias"}]}
            """);
        var image=new BufferedImage(8,8,BufferedImage.TYPE_INT_ARGB);
        image.setRGB(7,7,0xffffffff);
        ImageIO.write(image,"png",texture.toFile());
        var config=new TwilightConfig(false,true,false,true,40,100,10_000_000,10_000,true,true,List.of(),"auto",false,false,3);
        Map<String,byte[]> files=new LinkedHashMap<>();List<String> notices=new ArrayList<>();
        try(var index=ResourceIndex.build(List.of(new ContentSource("low",ContentSource.Kind.RESOURCE_PACK,low,1),
                new ContentSource("high",ContentSource.Kind.RESOURCE_PACK,source,2)),config)){
            assertTrue(DialogCompiler.compile(index,files,notices)>=2);
        }
        var catalog=com.siberanka.twilight.dialog.DialogGlyphCatalog.parse(JsonParser.parseString(
                new String(files.get(DialogCompiler.CATALOG_PATH),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject(),files::containsKey);
        var first=catalog.glyph("demo:base",'A');
        var second=catalog.glyph("demo:alias",'A');
        assertNotNull(first);assertNotNull(second);assertEquals(first.texture(),second.texture());
        assertEquals(9f,first.advance());assertEquals(-5f,catalog.glyph("demo:alias",'Z').advance());
        assertEquals(-3f,catalog.glyph("demo:base",'Z').advance());
        assertEquals(1L,files.keySet().stream().filter(p->p.matches("textures/twilight/dialog/g[0-9]+\\.png")).count());
        assertTrue(notices.stream().anyMatch(n->n.contains("reference cycle")));
    }

    @Test void nonDivisibleBookFontExtractsFloorCellsAndKeepsOriginalPixels() throws Exception {
        Path source=root.resolve("odd-grid"),font=source.resolve("assets/demo/font/book.json"),
            texture=source.resolve("assets/demo/textures/book.png");
        Files.createDirectories(font.getParent());Files.createDirectories(texture.getParent());
        JsonObject provider=new JsonObject();provider.addProperty("type","bitmap");
        provider.addProperty("file","demo:book.png");provider.addProperty("height",15);provider.addProperty("ascent",13);
        JsonArray chars=new JsonArray();chars.add("A"+"\0".repeat(15));chars.add("B"+"\0".repeat(15));
        for(int i=2;i<16;i++)chars.add("\0".repeat(16));
        provider.add("chars",chars);JsonArray providers=new JsonArray();providers.add(provider);
        JsonObject definition=new JsonObject();definition.add("providers",providers);Files.writeString(font,definition.toString());
        BufferedImage image=new BufferedImage(128,255,BufferedImage.TYPE_INT_ARGB);
        image.setRGB(7,14,0xffff0000);image.setRGB(0,15,0xff0000ff);image.setRGB(0,240,0xff00ff00);
        ImageIO.write(image,"png",texture.toFile());
        var config=new TwilightConfig(false,true,false,true,40,100,10_000_000,10_000,true,true,List.of(),"auto",false,false,3);
        Map<String,byte[]> files=new LinkedHashMap<>();List<String> notices=new ArrayList<>();
        try(var index=ResourceIndex.build(List.of(new ContentSource("test",ContentSource.Kind.RESOURCE_PACK,source,1)),config)){
            assertEquals(2,DialogCompiler.compile(index,files,notices));
        }
        var a=ImageIO.read(new java.io.ByteArrayInputStream(files.get("textures/twilight/dialog/g0001.png")));
        var b=ImageIO.read(new java.io.ByteArrayInputStream(files.get("textures/twilight/dialog/g0002.png")));
        assertEquals(8,a.getWidth());assertEquals(15,a.getHeight());
        assertEquals(0xffff0000,a.getRGB(7,14));assertEquals(0xff0000ff,b.getRGB(0,0));
        assertTrue(notices.stream().anyMatch(n->n.contains("truncates trailing pixels like Java")));
        var glyphs=JsonParser.parseString(new String(files.get(DialogCompiler.CATALOG_PATH),java.nio.charset.StandardCharsets.UTF_8))
            .getAsJsonObject().getAsJsonObject("fonts").getAsJsonObject("demo:book");
        assertEquals(9,glyphs.getAsJsonObject("65").get("advance").getAsInt());
        assertEquals(2,glyphs.getAsJsonObject("66").get("advance").getAsInt());
    }

    @Test void graphicalScenesKeepR4ActionsAndCompositeNegativeAdvances() throws Exception {
        Path source=root.resolve("scene"),font=source.resolve("assets/demo/font/book.json"),
                texture=source.resolve("assets/demo/textures/book.png"),
                lang=source.resolve("assets/demo/lang/en_us.json");
        Files.createDirectories(font.getParent());Files.createDirectories(texture.getParent());
        Files.createDirectories(lang.getParent());
        Files.writeString(font,"""
            {"providers":[{"type":"bitmap","file":"demo:book.png","height":24,"ascent":24,"chars":["AB"]},
             {"type":"space","advances":{"X":-25}}]}
            """);
        Files.writeString(lang,"{\"demo.overlay\":\"AXB\"}");
        var image=new BufferedImage(48,24,BufferedImage.TYPE_INT_ARGB);
        image.setRGB(23,23,0xffff0000);image.setRGB(24,0,0xff00ff00);
        ImageIO.write(image,"png",texture.toFile());
        var config=new TwilightConfig(false,true,false,true,40,100,10_000_000,10_000,true,true,List.of(),"auto",false,false,3);
        Map<String,byte[]> files=new LinkedHashMap<>();List<String> notices=new ArrayList<>();
        NormalDialogUi.install(files);
        var before=JsonParser.parseString(new String(files.get(NormalDialogUi.PATH),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        try(var index=ResourceIndex.build(List.of(new ContentSource("test",ContentSource.Kind.RESOURCE_PACK,source,1)),config)){
            assertEquals(2,DialogCompiler.compile(index,files,notices));
            assertEquals(3,GraphicalBodyCompiler.install(index,files,notices));
        }
        String key=com.siberanka.twilight.dialog.GraphicalBody.key(List.of(
                new com.siberanka.twilight.dialog.GraphicalBody.Run("demo:book","AXB")));
        var scene=ImageIO.read(new java.io.ByteArrayInputStream(files.get(GraphicalBodyCompiler.sceneTexture(key)+".png")));
        assertEquals(24,scene.getWidth());assertEquals(24,scene.getHeight());
        assertEquals(0xffff0000,scene.getRGB(23,23));assertEquals(0xff00ff00,scene.getRGB(0,0));
        var after=JsonParser.parseString(new String(files.get(NormalDialogUi.PATH),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(before.get("tw_cell"),after.get("tw_cell"));
        assertEquals(before.get("tw_exit_2"),after.get("tw_exit_2"));
        assertEquals(before.get("tw_inputs"),after.get("tw_inputs"));
        assertEquals(before.get("tw_grid_2_page"),after.get("tw_grid_2_page"));
        assertTrue(after.getAsJsonObject("tw_art_grid_2_page").toString().contains("tw_graphic_body"));
        assertTrue(after.getAsJsonObject("tw_art_grid_2").toString().contains("art_grid2"));
        assertTrue(after.getAsJsonObject("tw_graphic_body").toString().contains(key));
        assertTrue(after.getAsJsonObject("tw_graphic_body").toString().contains(GraphicalBodyCompiler.sceneTexture(key)));
        assertTrue(files.keySet().stream().noneMatch(p->p.length()>=80));
        Path zip=root.resolve("scenes.zip");
        try(var out=new java.util.zip.ZipOutputStream(Files.newOutputStream(zip))){
            out.putNextEntry(new java.util.zip.ZipEntry(com.siberanka.twilight.dialog.GraphicalBody.PATH));
            out.write(files.get(com.siberanka.twilight.dialog.GraphicalBody.PATH));out.closeEntry();
        }
        assertTrue(com.siberanka.twilight.dialog.GraphicalBody.read(zip).contains(key));
    }

    @Test void sourceMixedCompositionUsesAsciiAndPreservesTint() throws Exception {
        Path source=root.resolve("mixed-scenes"),font=source.resolve("assets/demo/font/book.json"),
                tex=source.resolve("assets/demo/textures/book.png"),
                ascii=source.resolve("assets/minecraft/textures/font/ascii.png");
        for(Path path:List.of(font,tex,ascii))Files.createDirectories(path.getParent());
        Files.writeString(font,"""
            {"providers":[{"type":"bitmap","file":"demo:book.png","height":24,"ascent":24,"chars":["A"]}]}
            """);
        var cover=new BufferedImage(24,24,BufferedImage.TYPE_INT_ARGB);cover.setRGB(0,0,0xffabcdef);
        ImageIO.write(cover,"png",tex.toFile());
        Path fn=source.resolve("data/demo/function/mixed.mcfunction");
        Files.createDirectories(fn.getParent());
        Files.writeString(fn,"""
            dialog show @s {body:[{contents:[{font:"demo:book",text:"A"},{font:"minecraft:default",text:"A",color:"#7b613a"}]}]}
            """);
        var atlas=new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);atlas.setRGB(8,32,0xffffffff);
        ImageIO.write(atlas,"png",ascii.toFile());
        var config=new TwilightConfig(false,true,false,true,40,100,10_000_000,10_000,true,true,List.of(),"auto",false,false,3);
        Map<String,byte[]> files=new LinkedHashMap<>();List<String> notices=new ArrayList<>();
        NormalDialogUi.install(files);
        var runs=List.of(new com.siberanka.twilight.dialog.GraphicalBody.Run("demo:book","A"),
                new com.siberanka.twilight.dialog.GraphicalBody.Run("minecraft:default","A",0x7b613a));
        try(var index=ResourceIndex.build(List.of(new ContentSource("test",ContentSource.Kind.RESOURCE_PACK,source,1)),config)){
            assertEquals(1,DialogCompiler.compile(index,files,notices));
            assertTrue(GraphicalBodyCompiler.install(index,files,notices,null)>=2);
        }
        String key=com.siberanka.twilight.dialog.GraphicalBody.key(runs);
        var scene=ImageIO.read(new java.io.ByteArrayInputStream(files.get(GraphicalBodyCompiler.sceneTexture(key)+".png")));
        boolean tinted=false;for(int y=0;y<scene.getHeight();y++)for(int x=0;x<scene.getWidth();x++)
            if(scene.getRGB(x,y)==0xff7b613a)tinted=true;
        assertTrue(tinted);
        assertTrue(notices.stream().anyMatch(n->n.contains("dialog source candidates")));
        var catalog=com.siberanka.twilight.dialog.DialogGlyphCatalog.parse(
                JsonParser.parseString(new String(files.get(DialogCompiler.CATALOG_PATH),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject(),
                files::containsKey);
        assertNotNull(catalog.glyph("minecraft:default",'A'));
        assertTrue(com.siberanka.twilight.dialog.RuntimeGlyphLayout.layout(runs,catalog).supported());
    }

    @Test void sourceTrailingCommaRemovalPreservesQuotedContent(){
        assertEquals("{text:'a,]',extra:[{text:'b'} ]}",DialogSceneSources.withoutTrailingCommas("{text:'a,]',extra:[{text:'b'}, ],}"));
    }

    @Test void sourceTemplatesResolveLiteralMacroStatesAndCenteredLayers() throws Exception {
        Path source=root.resolve("source-scenes");
        Path font=source.resolve("assets/demo/font/book.json"),texture=source.resolve("assets/demo/textures/book.png");
        Path lang=source.resolve("assets/demo/lang/en_us.json"),fn=source.resolve("data/demo/function/book.mcfunction");
        for(Path path:List.of(font,texture,lang,fn))Files.createDirectories(path.getParent());
        Files.writeString(font,"""
            {"providers":[{"type":"bitmap","file":"demo:book.png","height":24,"ascent":24,"chars":["AB"]},
              {"type":"space","advances":{"X":-25}}]}
            """);
        var image=new BufferedImage(48,24,BufferedImage.TYPE_INT_ARGB);
        image.setRGB(23,23,0xffff0000);image.setRGB(24,0,0xff00ff00);
        ImageIO.write(image,"png",texture.toFile());
        Files.writeString(lang,"""
            {"demo.template":"AX%1$s","demo.tab.idle":"B","demo.tab.active":"A"}
            """);
        Files.writeString(fn,"""
            data merge storage demo:tmp {state:"idle"}
            data modify storage demo:tmp state set value "active"
            $dialog show @s {type:"multi_action",title:"Book",body:[{type:"plain_message",contents:[{translate:"demo.template",font:"demo:book",with:[{translate:demo.tab.$(state)},]}]}]}
            """);
        var config=new TwilightConfig(false,true,false,true,40,100,10_000_000,10_000,true,true,List.of(),"auto",false,false,3);
        Map<String,byte[]> files=new LinkedHashMap<>();List<String> notices=new ArrayList<>();
        NormalDialogUi.install(files);
        try(var index=ResourceIndex.build(List.of(new ContentSource("test",ContentSource.Kind.RESOURCE_PACK,source,1)),config)){
            assertEquals(2,DialogCompiler.compile(index,files,notices));
            assertTrue(GraphicalBodyCompiler.install(index,files,notices)>=4);
        }
        for(String text:List.of("AXB","AXA")){
            String key=com.siberanka.twilight.dialog.GraphicalBody.key(List.of(
                    new com.siberanka.twilight.dialog.GraphicalBody.Run("demo:book",text)));
            assertTrue(files.containsKey(GraphicalBodyCompiler.sceneTexture(key)+".png"),text);
        }
        assertTrue(notices.stream().anyMatch(n->n.contains("dialog source candidates")));
    }

    @Test void stabilizesPlateRimWithoutMovingUvOrSolidGeometry(){
        var rim=JsonParser.parseString("""
            {"origin":[-6,1,-6],"size":[12,0,12],"pivot":[-1,1,1],"rotation":[0,0,0],
            "uv":{"up":{"uv":[12,12],"uv_size":[-12,-12]},"down":{"uv":[12,12],"uv_size":[-12,12]},
                  "east":{"uv":[0,0],"uv_size":[12,0]}}}
            """).getAsJsonObject();
        var up=rim.getAsJsonObject("uv").get("up").deepCopy();
        BedrockPackCompiler.stabilizePlanarCube(rim);
        assertEquals(0.99,rim.getAsJsonArray("origin").get(1).getAsDouble(),1e-9);
        assertEquals(0.02,rim.getAsJsonArray("size").get(1).getAsDouble(),1e-9);
        assertEquals(up,rim.getAsJsonObject("uv").get("up"));
        assertFalse(rim.getAsJsonObject("uv").has("east"));
        assertEquals(1,rim.getAsJsonArray("pivot").get(1).getAsInt());
        var solid=JsonParser.parseString("{\"origin\":[-5,0,-5],\"size\":[10,1,10],\"uv\":{}}").getAsJsonObject();
        var original=solid.deepCopy();BedrockPackCompiler.stabilizePlanarCube(solid);assertEquals(original,solid);
    }

}
