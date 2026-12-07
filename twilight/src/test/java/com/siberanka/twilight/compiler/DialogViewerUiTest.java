package com.siberanka.twilight.compiler;

import com.google.gson.JsonParser;
import com.siberanka.twilight.dialog.ViewerPalette;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

class DialogViewerUiTest {
    @Test void paletteAndMarkerAreBoundedAndOrdinaryChestDefinitionsRemainIntact(){
        var files=new HashMap<String,byte[]>();
        var chest=JavaContainerUi.chestScreen(false,false,true);
        files.put(JavaContainerUi.PATH,BedrockPackCompiler.jsonBytes(chest));
        files.put("twilight/dialog-glyphs.json",("""
            {"format":2,"fonts":{"demo:book":{
            "65":{"advance":20,"texture":"textures/twilight/dialog/g0001","width":20,"height":20,"ascent":20},
            "66":{"advance":12,"texture":"textures/twilight/dialog/g0002","width":12,"height":12,"ascent":12}}}}
            """).getBytes(StandardCharsets.UTF_8));
        files.put("textures/twilight/dialog/g0001.png",new byte[]{1});
        files.put("textures/twilight/dialog/g0002.png",new byte[]{2});
        assertEquals(2,DialogViewerUi.install(files));
        var after=JsonParser.parseString(new String(files.get(JavaContainerUi.PATH),StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(chest.get("small_chest_panel_top_half"),after.get("small_chest_panel_top_half"));
        assertEquals(chest.get("chest_label"),after.get("chest_label"));
        assertTrue(after.getAsJsonObject("large_chest_panel_top_half").toString().contains(ViewerPalette.MARKER));
        assertTrue(after.getAsJsonObject("tw_dialog_viewer_cell").toString().contains("#inventory_stack_count"));
        assertArrayEquals(new byte[]{1},files.get(ViewerPalette.TEXTURES+"2.png"));
        assertArrayEquals(new byte[]{2},files.get(ViewerPalette.TEXTURES+"3.png"));
        var palette=new ViewerPalette(List.of("textures/twilight/dialog/g0001","textures/twilight/dialog/g0002"));
        assertEquals(54,palette.frame(0).length);assertEquals(2,palette.frame(0)[0]);assertEquals(3,palette.frame(1)[0]);
        assertTrue(palette.frame(List.of(new com.siberanka.twilight.dialog.RuntimeGlyphLayout.Draw("missing",65,0,0,1,1,0xffffff))).isEmpty());
        assertFalse(palette.frame(List.of(new com.siberanka.twilight.dialog.RuntimeGlyphLayout.Draw("textures/twilight/dialog/g0001",65,0,0,1,1,0xffffff))).isEmpty());
    }
}
