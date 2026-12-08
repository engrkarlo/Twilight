/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.google.gson.JsonParser;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

class RuntimeGlyphLayoutTest {
    @TempDir Path root;
    private static final String METRICS="""
        {"format":2,"fonts":{
          "demo:book":{"65":{"advance":25,"texture":"textures/twilight/dialog/g0001","width":24,"height":24,"ascent":24},
                       "66":{"advance":25,"texture":"textures/twilight/dialog/g0002","width":24,"height":24,"ascent":24},
                       "88":{"advance":-25}},
          "minecraft:default":{"72":{"advance":6,"texture":"textures/twilight/dialog/ascii_72","width":8,"height":8,"ascent":7}},
          "demo:small":{"49":{"advance":4,"texture":"textures/twilight/dialog/g0003","width":4,"height":6,"ascent":5},
                        "50":{"advance":4,"texture":"textures/twilight/dialog/g0004","width":4,"height":6,"ascent":5}}
        }}
        """;
    static DialogGlyphCatalog catalog(){return DialogGlyphCatalog.parse(JsonParser.parseString(METRICS).getAsJsonObject(),name->true);}
    @Test void negativeAdvancesAndLayerOrderMatchLegacyGeometry(){
        var result=RuntimeGlyphLayout.layout(List.of(new GraphicalBody.Run("demo:book","AXB")),catalog());
        assertTrue(result.supported());
        var layout=result.layout();
        assertEquals(24,layout.width());assertEquals(24,layout.height());
        assertEquals(layout.draws().get(0).x(),layout.draws().get(1).x());
        assertEquals('B',layout.draws().getLast().codepoint());
        assertEquals(-24,layout.minY());
        assertEquals(List.of(25f),layout.lineAdvances());
    }
    @Test void dynamicPageNumbersUseSameCatalogWithoutSceneHashes(){
        var base=NbtMap.builder().putString("font","demo:book").putString("text","AXB\n").build();
        var heading=NbtMap.builder().putString("font","minecraft:default").putString("text","H")
                .putString("color","#7b613a").build();
        for(String number:List.of("1","2","12","21")){
            var digits=NbtMap.builder().putString("font","demo:small").putString("text",number)
                    .putString("color","#927359").build();
            var contents=base.toBuilder().putList("extra",NbtType.COMPOUND,List.of(heading,digits)).build();
            var body=NbtMap.builder().putString("type","plain_message").putInt("width",211)
                    .putCompound("contents",contents).build();
            var spacer=NbtMap.builder().putString("type","plain_message").putInt("width",1).putString("contents","").build();
            var action=NbtMap.builder().putString("label","Next").putCompound("action",
                    NbtMap.builder().putString("type","run_command").putString("command","trigger page set 2").build()).build();
            var dialog=NbtMap.builder().putString("type","multi_action").putString("title","Book")
                    .putList("body",NbtType.COMPOUND,List.of(body,spacer))
                    .putList("actions",NbtType.COMPOUND,List.of(action)).build();
            var result=RuntimeDialogLayout.resolve(dialog,catalog(),k->null);
            assertEquals(RuntimeDialogLayout.Status.READY,result.status());
            assertSame(dialog,result.page().original());
            assertEquals(211,result.page().bodies().getFirst().declaredWidth());
            var draws=result.page().bodies().getFirst().layout().draws();
            assertEquals(3+number.length(),draws.size());
            assertEquals(0x7b613a,draws.get(2).rgb());
            assertEquals(number.charAt(number.length()-1),draws.getLast().codepoint());
            assertEquals(0x927359,draws.getLast().rgb());
            assertEquals(action,result.page().original().getList("actions",NbtType.COMPOUND).getFirst());
        }
    }
    @Test void inheritedArtworkActionsFollowRenderedGlyphsNotNegativeSpacing(){
        var clickable=NbtMap.builder().putString("font","demo:book").putString("text","AX")
                .putCompound("click_event",NbtMap.builder().putString("action","run_command")
                        .putString("command","trigger page set 2").build())
                .putList("extra",NbtType.COMPOUND,List.of(NbtMap.builder().putString("text","B").build())).build();
        var body=NbtMap.builder().putString("type","plain_message").putCompound("contents",clickable).build();
        var dialog=NbtMap.builder().putCompound("body",body).build();
        var page=RuntimeDialogLayout.resolve(dialog,catalog(),k->null).page();
        assertNotNull(page);
        var draws=page.bodies().getFirst().layout().draws();
        var regions=page.bodies().getFirst().hitRegions();
        assertEquals(2,regions.size());
        assertEquals(List.of(0,2),draws.stream().map(RuntimeGlyphLayout.Draw::sourceIndex).toList());
        assertEquals(draws.getFirst().x(),regions.getFirst().x());
        assertEquals(draws.getLast().x(),regions.getLast().x());
        assertEquals(page.artworkActions().getFirst(),regions.getLast().button());
    }

    @Test void missingTextureAndUnsupportedContentFailClosed(){
        var missing=DialogGlyphCatalog.parse(JsonParser.parseString(METRICS).getAsJsonObject(),name->!name.contains("g0001"));
        assertEquals(RuntimeGlyphLayout.Failure.MISSING_GLYPH,RuntimeGlyphLayout.layout(
                List.of(new GraphicalBody.Run("demo:book","A")),missing).failure());
        assertEquals(RuntimeGlyphLayout.Failure.BUDGET,RuntimeGlyphLayout.layout(
                List.of(new GraphicalBody.Run("demo:book","A".repeat(2049))),catalog()).failure());
        var body=NbtMap.builder().putString("type","item").build();
        var dialog=NbtMap.builder().putCompound("body",body).build();
        assertEquals(RuntimeDialogLayout.Status.UNSUPPORTED_BODY,RuntimeDialogLayout.resolve(dialog,catalog(),k->null).status());
    }
    @Test void packReaderDoesNotInventMissingTextures() throws Exception{
        Path pack=root.resolve("pack.zip");
        try(var out=new ZipOutputStream(Files.newOutputStream(pack))){
            out.putNextEntry(new ZipEntry(DialogGlyphCatalog.PATH));out.write(METRICS.getBytes(java.nio.charset.StandardCharsets.UTF_8));out.closeEntry();
            out.putNextEntry(new ZipEntry("textures/twilight/dialog/g0001.png"));out.write(new byte[]{1});out.closeEntry();
        }
        var loaded=DialogGlyphCatalog.read(pack);
        assertNotNull(loaded.glyph("demo:book",'A'));
        assertNull(loaded.glyph("demo:book",'B'));
        assertEquals(-25f,loaded.glyph("demo:book",'X').advance());
    }
}
