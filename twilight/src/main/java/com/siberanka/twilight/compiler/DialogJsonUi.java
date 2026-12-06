/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;

/** One reusable factory item per Form response slot. Uses native collection indices, not hand-assigned indices. */
final class DialogJsonUi {
    private DialogJsonUi(){}
    // Logical coordinates remain 280x280 on the wire. A 196-unit centered
    // presentation fits the same vertical space as vanilla's 200-unit form.
    private static final String SCALE="0.7";
    static JsonObject build(){
        JsonObject root=JsonParser.parseString("""
            {"namespace":"server_form",
             "main_screen_content":{"type":"panel","size":["100%","100%"],"controls":[
               {"server_form_factory":{"type":"factory","size":["100%","100%"],"control_ids":{"long_form":"@server_form.twilight_native_form","custom_form":"@server_form.custom_form"}}}]},
             "twilight_native_form":{"type":"panel","size":["100%","100%"],"anchor_from":"center","anchor_to":"center","clips_children":false,"bindings":[{"binding_name":"#title_text"}],"controls":[
               {"vanilla@server_form.long_form":{"bindings":[{"binding_name":"#title_text"},{"binding_type":"view","source_property_name":"((#title_text - 'twilight:dialog:v2') = #title_text)","target_property_name":"#visible"}]}},
               {"graphical@server_form.twilight_dialog_route":{"bindings":[{"binding_name":"#title_text"},{"binding_type":"view","source_property_name":"(not ((#title_text - 'twilight:dialog:v2') = #title_text))","target_property_name":"#visible"}]}}]},
             "twilight_dialog_route":{"type":"panel","size":[196,196],"anchor_from":"center","anchor_to":"center","clips_children":false,"layer":10,"controls":[
                 {"slots":{"type":"collection_panel","size":["100%","100%"],"clips_children":false,"anchor_from":"top_left","anchor_to":"top_left","collection_name":"form_buttons",
                   "factory":{"name":"buttons","control_ids":{"button":"server_form.twilight_dialog_slot","label":"server_form.twilight_dialog_slot","header":"server_form.twilight_dialog_slot","divider":"@settings_common.option_group_section_divider"}},
                   "bindings":[{"binding_name":"#form_button_contents","binding_name_override":"#collection_length"}]}}]},
             "twilight_dialog_slot":{"type":"panel","size":["100%","100%"],"anchor_from":"top_left","anchor_to":"top_left","clips_children":false,"controls":[]}}
            """).getAsJsonObject();
        JsonArray controls=root.getAsJsonObject("twilight_dialog_slot").getAsJsonArray("controls");
        // Wire: tw + x/y/width/height (three ASCII digits each) + kind + | + text.
        for(char kind:new char[]{'i','b','t','c','a'}){
            JsonObject box=JsonParser.parseString("""
                {"type":"panel","size":[1,1],"anchor_from":"top_left","anchor_to":"top_left","use_anchored_offset":true,"clips_children":false,
                 "property_bag":{"#anchored_offset_value_x":0.0,"#anchored_offset_value_y":0.0,"#size_binding_x_absolute":1.0,"#size_binding_y_absolute":1.0},"bindings":[],"controls":[]}
                """).getAsJsonObject();
            JsonArray bindings=box.getAsJsonArray("bindings");
            bindings.add(collection("#form_button_text"));
            bindings.add(view("(("+slice(14,15)+") = '"+kind+"')","#visible"));
            bindings.add(view(coordinate(2,5),"#anchored_offset_value_x"));
            bindings.add(view(coordinate(5,8),"#anchored_offset_value_y"));
            bindings.add(view(coordinate(8,11),"#size_binding_x_absolute"));
            bindings.add(view(coordinate(11,14),"#size_binding_y_absolute"));
            JsonArray children=box.getAsJsonArray("controls");
            boolean image=kind=='i'||kind=='b',click=kind=='b'||kind=='c'||kind=='a';
            if(image){
                JsonObject visual=JsonParser.parseString("""
                    {"type":"image","size":["100%","100%"],"texture":"textures/ui/white_background","bindings":[]}
                    """).getAsJsonObject();
                visual.getAsJsonArray("bindings").add(collection("#form_button_text"));
                visual.getAsJsonArray("bindings").add(view(payload(),"#texture"));
                children.add(named("art",visual));
            }
            if(click){
                JsonObject button=JsonParser.parseString("""
                    {"$pressed_button_name":"button.form_button_click","size":["100%","100%"],"layer":3,"default_control":"idle","hover_control":"hover","pressed_control":"pressed",
                    "bindings":[{"binding_type":"collection_details","binding_collection_name":"form_buttons"}],
                    "controls":[{"idle":{"type":"panel","size":["100%","100%"]}},{"hover":{"type":"image","texture":"textures/ui/white_background","alpha":0.12,"size":["100%","100%"]}},{"pressed":{"type":"image","texture":"textures/ui/white_background","alpha":0.24,"size":["100%","100%"]}}]}
                    """).getAsJsonObject();
                if(kind=='a')button.getAsJsonArray("controls").get(0).getAsJsonObject().add("idle",JsonParser.parseString("""
                    {"type":"image","texture":"textures/ui/white_background","color":[0.25,0.25,0.25],"size":["100%","100%"]}
                    """));
                children.add(named("click@common.button",button));
            }
            if(!image){
                JsonObject label=JsonParser.parseString("""
                    {"type":"label","size":["100%","100%"],"text":"#text","localize":false,"shadow":false,"layer":4,"text_alignment":"left","property_bag":{"#text":""},"bindings":[]}
                    """).getAsJsonObject();
                if(kind=='a')label.addProperty("text_alignment","center");
                label.getAsJsonArray("bindings").add(collection("#form_button_text"));
                label.getAsJsonArray("bindings").add(view(payload(),"#text"));
                children.add(named("caption",label));
            }
            for(JsonElement child:children){
                JsonObject actual=child.getAsJsonObject().entrySet().iterator().next().getValue().getAsJsonObject();
                actual.add("size",JsonParser.parseString("[1,1]"));
                actual.addProperty("anchor_from","top_left");
                actual.addProperty("anchor_to","top_left");
                actual.addProperty("use_anchored_offset",true);
                JsonObject bag=actual.has("property_bag")?actual.getAsJsonObject("property_bag"):new JsonObject();
                box.getAsJsonObject("property_bag").entrySet().forEach(e->bag.add(e.getKey(),e.getValue().deepCopy()));
                actual.add("property_bag",bag);
                JsonArray actualBindings=actual.getAsJsonArray("bindings");
                // Insert the geometry before texture/text bindings, preserving native collection details.
                JsonArray all=new JsonArray();
                for(JsonElement binding:bindings)all.add(binding.deepCopy());
                for(JsonElement binding:actualBindings)all.add(binding.deepCopy());
                actual.add("bindings",all);
            }
            box.add("size",JsonParser.parseString("[\"100%\",\"100%\"]"));
            box.remove("use_anchored_offset");
            box.remove("property_bag");
            // Only the discriminator is needed on the wrapper.
            while(bindings.size()>2)bindings.remove(bindings.size()-1);
            controls.add(named("kind_"+kind,box));
        }
        return root;
    }
    // Geyser's legacy serializer adds a leading reset. Strip it before decoding fixed ASCII fields.
    private static final String WIRE="(#form_button_text - '§r')";
    private static String slice(int begin,int end){return "(('%."+end+"s' * "+WIRE+") - ('%."+begin+"s' * "+WIRE+"))";}
    // The documented numeric conversion is number + string, not string - 0.
    // Keep it explicit before scaling coordinates to presentation units.
    private static String coordinate(int begin,int end){return "("+SCALE+" * (0 + "+slice(begin,end)+"))";}
    private static String payload(){return "("+WIRE+" - ('%.16s' * "+WIRE+"))";}
    private static JsonObject named(String name,JsonObject value){JsonObject j=new JsonObject();j.add(name,value);return j;}
    private static JsonObject collection(String field){JsonObject j=new JsonObject();j.addProperty("binding_type","collection");j.addProperty("binding_collection_name","form_buttons");j.addProperty("binding_name",field);j.addProperty("binding_condition","always");return j;}
    private static JsonObject view(String expr,String target){JsonObject j=new JsonObject();j.addProperty("binding_type","view");j.addProperty("source_property_name",expr);j.addProperty("target_property_name",target);j.addProperty("binding_condition","always");return j;}
}
