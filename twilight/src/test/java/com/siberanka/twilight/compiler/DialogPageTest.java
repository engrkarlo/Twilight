/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.JsonParser;
import com.siberanka.twilight.dialog.GraphicalBody.Run;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DialogPageTest {
    private final DialogPageLayout layout=new DialogPageLayout(JsonParser.parseString("""
        {"book:art":{
          "65":{"advance":5,"ascent":3,"width":4,"height":4,"texture":"textures/twilight/dialog/g0001"},
          "66":{"advance":5,"ascent":3,"width":4,"height":4,"texture":"textures/twilight/dialog/g0002",
                "927359":"textures/twilight/dialog/t0001"},
          "60":{"advance":-5}
        }}
        """).getAsJsonObject(), Map.of("book.title","Recipes"));

    @Test void runtimeSubstitutionKeepsOverlaysTintAndLineOrigins(){
        var first=layout.layout(List.of(new Run("book:art","A<"),new Run("book:art","B",0x927359)));
        var next=layout.layout(List.of(new Run("book:art","AA\n"),new Run("book:art","B",0x927359)));
        assertNotNull(first);
        assertNotNull(next);
        assertEquals(first.sprites().getFirst().x(),first.sprites().getLast().x());
        assertEquals(0, first.sprites().getLast().y());
        assertEquals(9, next.sprites().getLast().y());
        assertEquals("textures/twilight/dialog/t0001",next.sprites().getLast().texture());
        assertNotEquals(DialogPageUi.encode(first),DialogPageUi.encode(next));
        assertEquals("Recipes",layout.translate("book.title","book.title"));
        assertEquals("Rezepte",layout.translate("book.title","Rezepte"));
        assertNull(layout.layout(List.of(new Run("book:art","Z"))));
        assertEquals("textures/twilight/dialog/g0002",layout.layout(List.of(new Run("book:art","B",0xff0000))).sprites().getFirst().texture());
    }

    @Test void everyDrawHasAUniqueIndexedSlotAndFieldsDecodeAtTheClientOffsets(){
        var full=layout.layout(List.of(new Run("book:art",("A".repeat(16)+"\n").repeat(12))));
        assertNotNull(full);
        var groups=DialogPageUi.encode(full);
        assertEquals(DialogPageUi.TITLE_SLOT,groups.size());
        for(String group:groups){
            assertEquals(8*18,group.length());
            for(int i=0;i<8;i++){
                String record=group.substring(i*18,i*18+18);
                assertEquals('A'+i,record.charAt(0));
                assertTrue(Integer.parseInt(record.substring(1,4))<248);
                assertTrue(Integer.parseInt(record.substring(4,7))<168);
                assertEquals("004004g0001",record.substring(7));
            }
        }
        assertNull(layout.layout(List.of(new Run("book:art",("A".repeat(16)+"\n").repeat(12)+"A"))));
    }

    @Test void translatedRecipeNameIncludesAccentsEvenWithExistingAsciiFont() throws Exception {
        var config=new com.siberanka.twilight.config.TwilightConfig(false,true,false,true,40,100,10_000_000,10_000,true,true,List.of(),"auto",false,false,3);
        Map<String,byte[]> files=new HashMap<>();
        var fonts=JsonParser.parseString("{'minecraft:default':{}}").getAsJsonObject();
        try(var resources=com.siberanka.twilight.source.ResourceIndex.build(List.of(),config)){
            DialogPageAssets.install(resources,fonts,Map.of("recipe.puree","Vegetable Purée"),files,new ArrayList<>());
        }
        var catalog=JsonParser.parseString(new String(files.get(DialogPageLayout.PATH),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        var menu=new DialogPageLayout(catalog.getAsJsonObject("fonts"),Map.of());
        var page=menu.layout(List.of(new Run("minecraft:default","Vegetable Purée",0x7b613a)));
        assertNotNull(page);
        assertTrue(page.sprites().stream().allMatch(sprite->files.containsKey(sprite.texture()+".png")));
    }

    @Test void identicalGlyphTexturesShareTintAcrossFontProviders() throws Exception {
        var fonts=JsonParser.parseString("""
            {"demo:first":{"65":{"texture":"textures/twilight/dialog/g0001"}},
             "demo:second":{"66":{"texture":"textures/twilight/dialog/g0002"}}}
            """).getAsJsonObject();
        var cell=new java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_ARGB);
        cell.setRGB(0,0,0xffffffff);
        byte[] png=TextureSet.png(cell);
        var files=new HashMap<String,byte[]>();
        files.put("textures/twilight/dialog/g0001.png",png);
        files.put("textures/twilight/dialog/g0002.png",png.clone());
        assertEquals(1,DialogPageAssets.installTintVariants(fonts,Set.of(0x7b613a),files));
        var first=fonts.getAsJsonObject("demo:first").getAsJsonObject("65").get("7b613a").getAsString();
        var second=fonts.getAsJsonObject("demo:second").getAsJsonObject("66").get("7b613a").getAsString();
        assertEquals(first,second);
        assertTrue(files.containsKey(first+".png"));
        assertEquals(3,files.size());
    }

    @Test void deployedCatalogRejectsMissingBaseAndUsesBaseForMissingTint() throws Exception {
        var fonts=JsonParser.parseString("""
            {"fonts":{"demo:art":{"65":{"advance":5,"ascent":3,"width":4,"height":4,
            "texture":"textures/twilight/dialog/g0001","7b613a":"textures/twilight/dialog/t0001"},
            "66":{"advance":5,"ascent":3,"width":4,"height":4,"texture":"textures/twilight/dialog/g0002"}}},
            "language":{}}
            """);
        var pack=java.nio.file.Files.createTempFile("dialog-catalog",".zip");
        try {
            try(var out=new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(pack))){
                out.putNextEntry(new java.util.zip.ZipEntry(DialogPageLayout.PATH));
                out.write(fonts.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.closeEntry();
                var cell=new java.awt.image.BufferedImage(4,4,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                cell.setRGB(0,0,0xffffffff);
                out.putNextEntry(new java.util.zip.ZipEntry("textures/twilight/dialog/g0001.png"));
                out.write(TextureSet.png(cell));
                out.closeEntry();
            }
            var deployed=DialogPageLayout.read(pack);
            var colored=deployed.layout(List.of(new Run("demo:art","A",0x7b613a)));
            assertNotNull(colored);
            assertEquals("textures/twilight/dialog/g0001",colored.sprites().getFirst().texture());
            assertNull(deployed.layout(List.of(new Run("demo:art","B"))));
        }finally{
            java.nio.file.Files.deleteIfExists(pack);
        }
    }

    @Test void deployedLocaleOverridesVanillaAndFallsBackToPackEnglish() throws Exception {
        var pack=java.nio.file.Files.createTempFile("dialog-locales",".zip");
        try{
            try(var out=new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(pack))){
                var entries=Map.of(DialogPageLayout.PATH,"{\"fonts\":{},\"language\":{\"book.title\":\"Recipes\"}}",
                        "twilight/lang/de_de.json","{\"book.title\":\"Kochbuch\",\"gui.ok\":\"Weiter\"}",
                        "twilight/lang/en_us.json","{\"book.title\":\"Recipes\",\"gui.ok\":\"Continue\"}");
                for(var entry:entries.entrySet()){
                    out.putNextEntry(new java.util.zip.ZipEntry(entry.getKey()));
                    out.write(entry.getValue().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    out.closeEntry();
                }
            }
            var deployed=DialogPageLayout.read(pack);
            assertEquals("Weiter",deployed.translate("gui.ok","de_DE","OK"));
            assertEquals("Continue",deployed.translate("gui.ok","en_us","OK"));
            assertEquals("Recipes",deployed.translate("book.title","fr_fr","book.title"));
            assertEquals("D'accord",deployed.translate("gui.ok","fr_fr","D'accord"));
        }finally{java.nio.file.Files.deleteIfExists(pack);}
    }

    @Test void sharedRuntimeLayoutComposesMultipleBodiesWithoutChangingActions() {
        var first=org.cloudburstmc.nbt.NbtMap.builder().putString("type","plain_message")
                .putCompound("contents",org.cloudburstmc.nbt.NbtMap.builder()
                        .putString("font","book:art").putString("text","A").build()).build();
        var next=org.cloudburstmc.nbt.NbtMap.builder().putString("type","plain_message")
                .putCompound("contents",org.cloudburstmc.nbt.NbtMap.builder()
                        .putString("font","book:art").putString("text","B")
                        .putCompound("click_event",org.cloudburstmc.nbt.NbtMap.builder()
                                .putString("action","run_command").putString("command","trigger page set 2").build()).build()).build();
        var original=org.cloudburstmc.nbt.NbtMap.builder().putList("body",org.cloudburstmc.nbt.NbtType.COMPOUND,List.of(first,next)).build();
        var result=layout.resolve(original,k->null);
        assertEquals("READY",result.reason());
        assertNotNull(result.page());
        assertEquals(2,result.page().sprites().size());
        assertEquals("textures/twilight/dialog/g0001",result.page().sprites().getFirst().texture());
        assertEquals("textures/twilight/dialog/g0002",result.page().sprites().getLast().texture());
        assertTrue(result.page().sprites().getLast().y()>result.page().sprites().getFirst().y());
        assertEquals("trigger page set 2",result.artworkActions().getFirst().getCompound("action").getString("command"));
        assertEquals(List.of(first,next),original.getList("body",org.cloudburstmc.nbt.NbtType.COMPOUND));
    }

    @Test void positionedArtworkUsesExactRectangularBoundsAndRejectsOverlap(){
        var button=org.cloudburstmc.nbt.NbtMap.builder().putString("label","Next").build();
        var other=org.cloudburstmc.nbt.NbtMap.builder().putString("label","Previous").build();
        var page=new DialogPageLayout.Page(100,100,List.of());
        var a=new DialogPageLayout.HitRegion(10,20,5,6,0,button);
        var b=new DialogPageLayout.HitRegion(15,20,5,6,1,button);
        var resolved=new DialogPageLayout.ResolvedPage("READY",page,List.of(button),List.of(a,b));
        assertEquals("[tw:hit]084054010006",DialogPageUi.encodeHits(resolved).get(button));
        var overlap=new DialogPageLayout.HitRegion(12,20,5,6,2,other);
        assertTrue(DialogPageUi.encodeHits(new DialogPageLayout.ResolvedPage("READY",page,List.of(button,other),List.of(a,b,overlap))).isEmpty());
        var gap=new DialogPageLayout.HitRegion(16,20,5,6,1,button);
        assertTrue(DialogPageUi.encodeHits(new DialogPageLayout.ResolvedPage("READY",page,List.of(button),List.of(a,gap))).isEmpty());
    }

    @Test void experimentalControlsAreNotGeneratedUnlessRequested(){
        var files=new HashMap<String,byte[]>();
        DialogPageUi.install(files,true);
        var ui=JsonParser.parseString(new String(files.get(JavaContainerUi.PATH),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertTrue(ui.has("tw_art_hit"));
        assertTrue(ui.getAsJsonObject("tw_art_hit").toString().contains("common.container_slot_button_prototype"));
    }

    @Test void bothChestProfilesKeepTheirExistingRoutes(){
        var files=new HashMap<String,byte[]>();
        var chest=JavaContainerUi.chestScreen(true,true,true);
        var original=chest.getAsJsonObject("large_chest_screen").getAsJsonArray("variables").deepCopy();
        files.put(JavaContainerUi.PATH,BedrockPackCompiler.jsonBytes(chest));
        DialogPageUi.install(files);
        var ui=JsonParser.parseString(new String(files.get(JavaContainerUi.PATH),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        var routes=ui.getAsJsonObject("large_chest_screen").getAsJsonArray("variables");
        for(int i=0;i<original.size();i++)assertEquals(original.get(i),routes.get(i));
        assertTrue(routes.get(original.size()).toString().contains(DialogPageUi.TITLE));
        assertEquals(chest.get("small_chest_screen"),ui.get("small_chest_screen"));
        assertTrue(ui.has("tw_glyph_7"));
        for(int i=0;i<DialogPageUi.GROUP;i++){
            var glyph=ui.getAsJsonObject("tw_glyph_"+i);
            assertFalse(glyph.toString().contains("#tw_raw"));
            assertFalse(glyph.toString().contains("#tw_rec"));
            assertTrue(glyph.getAsJsonObject("property_bag").has("#texture"));
            assertTrue(glyph.getAsJsonArray("bindings").toString().contains("#hover_text"));
        }
        assertEquals("top_middle",ui.getAsJsonObject("tw_page_content").get("anchor_from").getAsString());
        assertEquals(248,ui.getAsJsonObject("tw_page_content").getAsJsonArray("size").get(0).getAsInt());
        assertFalse(ui.has("tw_art_hit")); // unchanged default carrier
        assertEquals("collection_panel",ui.getAsJsonObject("tw_live_dialog").get("type").getAsString());
        var canvas=ui.getAsJsonObject("tw_page_content").getAsJsonArray("controls").get(0).getAsJsonObject().getAsJsonObject("art");
        assertEquals("container_items",canvas.get("collection_name").getAsString());
        assertTrue(ui.getAsJsonObject("tw_page_label").toString().contains("[tw:caption]"));
    }
}
