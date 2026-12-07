/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import com.siberanka.twilight.dialog.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Marker-scoped, read-only glyph gallery. The live diagnostic validates inventory
 * collection -> stack-count -> image binding before attempting arbitrary positioning. */
final class DialogViewerUi {
    private DialogViewerUi(){}
    static int install(Map<String,byte[]> files){
        byte[] metrics=files.get(DialogGlyphCatalog.PATH);
        byte[] chestBytes=files.get(JavaContainerUi.PATH);
        // Reuse the existing Java-layout patch; never replace an unrelated chest pack.
        if(metrics==null||chestBytes==null)return 0;
        var root=JsonParser.parseString(new String(metrics,StandardCharsets.UTF_8)).getAsJsonObject();
        var fonts=root.getAsJsonObject("fonts");
        var candidates=new LinkedHashMap<String,Integer>();
        for(var font:fonts.entrySet())for(var entry:font.getValue().getAsJsonObject().entrySet()){
            var glyph=entry.getValue().getAsJsonObject();
            if(!glyph.has("texture"))continue;
            String name=glyph.get("texture").getAsString();
            if(files.containsKey(name+".png"))
                candidates.put(name,glyph.get("height").getAsInt());
        }
        var selected=candidates.entrySet().stream().sorted(
                Comparator.<Map.Entry<String,Integer>>comparingInt(Map.Entry::getValue).reversed()
                        .thenComparing(Map.Entry::getKey)).limit(ViewerPalette.MAX).map(Map.Entry::getKey).toList();
        if(selected.size()<2)return 0;
        var palette=new ViewerPalette(selected);
        var chest=JsonParser.parseString(new String(chestBytes,StandardCharsets.UTF_8)).getAsJsonObject();
        var half=chest.getAsJsonObject("large_chest_panel_top_half");
        if(half==null)return 0;
        // The stack-count binding is the same one used by the vanilla count label.
        // It is intentionally a gallery, not an assumption about dynamic offset/size support.
        var cell=JsonParser.parseString("""
            {"type":"image","size":[18,18],"layer":9,"keep_ratio":true,
             "texture":"#texture","bindings":[
               {"binding_type":"collection","binding_collection_name":"container_items","binding_name":"#inventory_stack_count"},
               {"binding_type":"view","source_property_name":"('textures/twilight/dialog/viewer/' + #inventory_stack_count)","target_property_name":"#texture"},
               {"binding_type":"view","source_property_name":"(not ((#inventory_stack_count = '') or (#inventory_stack_count = '1')))","target_property_name":"#visible"}
             ]}
            """).getAsJsonObject();
        chest.add("tw_dialog_viewer_cell",cell);
        var overlay=JsonParser.parseString("""
            {"type":"grid","size":[162,108],"grid_dimensions":[9,6],
             "anchor_from":"top_left","anchor_to":"top_left","offset":[7,10],
             "layer":20,"collection_name":"container_items","grid_item_template":"chest.tw_dialog_viewer_cell",
             "ignored":"(($container_title - '[tw:viewer:v1]') = $container_title)"}
            """).getAsJsonObject();
        var ref=new JsonObject();ref.add("tw_dialog_viewer_gallery",overlay);
        var values=new JsonArray();values.add(ref);
        var change=new JsonObject();change.addProperty("array_name","controls");
        change.addProperty("operation","insert_back");change.add("value",values);
        var mods=half.getAsJsonArray("modifications");
        if(mods==null){mods=new JsonArray();half.add("modifications",mods);}
        mods.add(change);
        for(int i=0;i<selected.size();i++)
            files.put(ViewerPalette.TEXTURES+(i+2)+".png",files.get(selected.get(i)+".png"));
        files.put(ViewerPalette.PATH,BedrockPackCompiler.jsonBytes(palette.json()));
        files.put(JavaContainerUi.PATH,BedrockPackCompiler.jsonBytes(chest));
        return selected.size();
    }
}
