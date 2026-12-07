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
        var scene=ImageIO.read(new java.io.ByteArrayInputStream(files.get("textures/twilight/dialog_scene/"+key+".png")));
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
        Path zip=root.resolve("scenes.zip");
        try(var out=new java.util.zip.ZipOutputStream(Files.newOutputStream(zip))){
            out.putNextEntry(new java.util.zip.ZipEntry(com.siberanka.twilight.dialog.GraphicalBody.PATH));
            out.write(files.get(com.siberanka.twilight.dialog.GraphicalBody.PATH));out.closeEntry();
        }
        assertTrue(com.siberanka.twilight.dialog.GraphicalBody.read(zip).contains(key));
    }

    @Test void learnedMixedCompositionUsesAsciiAndPreservesTint() throws Exception {
        Path source=root.resolve("learned-scenes"),font=source.resolve("assets/demo/font/book.json"),
                tex=source.resolve("assets/demo/textures/book.png"),
                ascii=source.resolve("assets/minecraft/textures/font/ascii.png");
        for(Path path:List.of(font,tex,ascii))Files.createDirectories(path.getParent());
        Files.writeString(font,"""
            {"providers":[{"type":"bitmap","file":"demo:book.png","height":24,"ascent":24,"chars":["A"]}]}
            """);
        var cover=new BufferedImage(24,24,BufferedImage.TYPE_INT_ARGB);cover.setRGB(0,0,0xffabcdef);
        ImageIO.write(cover,"png",tex.toFile());
        var atlas=new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);atlas.setRGB(8,32,0xffffffff);
        ImageIO.write(atlas,"png",ascii.toFile());
        var config=new TwilightConfig(false,true,false,true,40,100,10_000_000,10_000,true,true,List.of(),"auto",false,false,3);
        Map<String,byte[]> files=new LinkedHashMap<>();List<String> notices=new ArrayList<>();
        NormalDialogUi.install(files);
        var runs=List.of(new com.siberanka.twilight.dialog.GraphicalBody.Run("demo:book","A"),
                new com.siberanka.twilight.dialog.GraphicalBody.Run("minecraft:default","A",0x7b613a));
        try(var index=ResourceIndex.build(List.of(new ContentSource("test",ContentSource.Kind.RESOURCE_PACK,source,1)),config)){
            assertEquals(1,DialogCompiler.compile(index,files,notices));
            assertTrue(GraphicalBodyCompiler.install(index,files,notices,null,List.of(runs))>=2);
        }
        String key=com.siberanka.twilight.dialog.GraphicalBody.key(runs);
        var scene=ImageIO.read(new java.io.ByteArrayInputStream(files.get("textures/twilight/dialog_scene/"+key+".png")));
        boolean tinted=false;for(int y=0;y<scene.getHeight();y++)for(int x=0;x<scene.getWidth();x++)
            if(scene.getRGB(x,y)==0xff7b613a)tinted=true;
        assertTrue(tinted);
        assertTrue(notices.stream().anyMatch(n->n.contains("1 learned")));
    }

    @Test void orderedRegistrationSuppliesExactDisplayedPageNumber() throws Exception {
        Path source=root.resolve("numbered"), data=source.resolve("data/demo");
        Map<String,String> entries=Map.of(
                "function/book/register_pages.mcfunction","scoreboard players set $global demo 1\nfunction #demo:book/pages",
                "function/book/open.mcfunction","execute store result storage demo:tmp book.data.current_page int 1 run scoreboard players remove $display demo 1",
                "tags/function/book/pages.json","{\"values\":[\"demo:book/front/register\",\"demo:book/inside/register\"]}",
                "function/book/front/register.mcfunction","execute store result storage demo:tmp register.page_number int 1 run scoreboard players get $global demo\ndata modify storage demo:tmp register.dialog_function set value \"demo:book/front/page\"",
                "function/book/inside/register.mcfunction","execute store result storage demo:tmp register.page_number int 1 run scoreboard players get $global demo\ndata modify storage demo:tmp register.dialog_function set value \"demo:book/inside/page\"",
                "function/book/inside/page.mcfunction","$dialog show @s {body:[{contents:{font:\"demo:book\",text:\"A$(current_page)\",color:\"#7b613a\"}}]}");
        for(var e:entries.entrySet()){Path path=data.resolve(e.getKey());Files.createDirectories(path.getParent());Files.writeString(path,e.getValue());}
        var config=new TwilightConfig(false,true,false,true,40,100,10_000_000,10_000,true,true,List.of(),"auto",false,false,3);
        var notices=new ArrayList<String>();
        try(var index=ResourceIndex.build(List.of(new ContentSource("test",ContentSource.Kind.RESOURCE_PACK,source,1)),config)){
            var candidates=DialogSceneSources.collect(index,Map.of(),notices);
            assertTrue(candidates.contains(List.of(new com.siberanka.twilight.dialog.GraphicalBody.Run("demo:book","A1",0x7b613a))),notices.toString());
        }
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
            assertTrue(files.containsKey("textures/twilight/dialog_scene/"+key+".png"),text);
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
