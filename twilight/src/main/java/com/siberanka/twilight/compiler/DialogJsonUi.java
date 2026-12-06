/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;

/** One reusable factory item per Form response slot. Uses native collection indices, not hand-assigned indices. */
final class DialogJsonUi {
    private DialogJsonUi(){}
    static JsonObject build(){
        JsonObject root=JsonParser.parseString("""
            {"namespace":"server_form",
             "main_screen_content":{"type":"panel","size":[0,0],"controls":[
               {"server_form_factory":{"type":"factory","control_ids":{"long_form":"@server_form.twilight_native_form","custom_form":"@server_form.custom_form"}}}]},
             "twilight_native_form":{"type":"panel","size":[0,0],"clips_children":false,"bindings":[{"binding_name":"#title_text"}],"controls":[
               {"vanilla@server_form.long_form":{"bindings":[{"binding_name":"#title_text"},{"binding_type":"view","source_control_name":"twilight_native_form","source_property_name":"((#title_text - 'twilight:dialog:v2') = #title_text)","target_property_name":"#visible"}]}},
               {"graphical@server_form.twilight_dialog_route":{"bindings":[{"binding_type":"view","source_control_name":"twilight_native_form","source_property_name":"(not ((#title_text - 'twilight:dialog:v2') = #title_text))","target_property_name":"#visible"}]}}]},
             "twilight_dialog_route":{"type":"panel","size":[280,280],"anchor_from":"center","anchor_to":"center","clips_children":false,"layer":10,"controls":[
                 {"slots":{"type":"stack_panel","orientation":"horizontal","size":[280,0],"clips_children":false,"anchor_from":"top_left","anchor_to":"top_left","collection_name":"form_buttons",
                   "factory":{"name":"buttons","control_ids":{"button":"server_form.twilight_dialog_slot","label":"server_form.twilight_dialog_slot","header":"server_form.twilight_dialog_slot","divider":"@settings_common.option_group_section_divider"}},
                   "bindings":[{"binding_name":"#form_button_contents","binding_name_override":"#collection_length"}]}}]},
             "twilight_dialog_slot":{"type":"panel","size":[0,0],"anchor_from":"top_left","anchor_to":"top_left","clips_children":false,"controls":[]}}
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
            bindings.add(view("("+slice(2,5)+" - 0)","#anchored_offset_value_x"));
            bindings.add(view("("+slice(5,8)+" - 0)","#anchored_offset_value_y"));
            bindings.add(view("("+slice(8,11)+" - 0)","#size_binding_x_absolute"));
            bindings.add(view("("+slice(11,14)+" - 0)","#size_binding_y_absolute"));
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
                    {"type":"button","size":["100%","100%"],"layer":3,"default_control":"idle","hover_control":"hover","pressed_control":"pressed",
                    "bindings":[{"binding_type":"collection_details","binding_collection_name":"form_buttons"}],
                    "button_mappings":[{"from_button_id":"button.menu_select","to_button_id":"button.form_button_click","mapping_type":"pressed"},{"from_button_id":"button.menu_ok","to_button_id":"button.form_button_click","mapping_type":"focused"},{"from_button_id":"button.menu_select","to_button_id":"button.form_button_click","mapping_type":"focused"}],
                    "controls":[{"idle":{"type":"panel","size":["100%","100%"]}},{"hover":{"type":"image","texture":"textures/ui/white_background","alpha":0.12,"size":["100%","100%"]}},{"pressed":{"type":"image","texture":"textures/ui/white_background","alpha":0.24,"size":["100%","100%"]}}]}
                    """).getAsJsonObject();
                if(kind=='a')button.getAsJsonArray("controls").get(0).getAsJsonObject().add("idle",JsonParser.parseString("""
                    {"type":"image","texture":"textures/ui/white_background","color":[0.25,0.25,0.25],"size":["100%","100%"]}
                    """));
                children.add(named("click",button));
            }
            if(!image){
                JsonObject label=JsonParser.parseString("""
                    {"type":"label","size":["100%","100%"],"text":"#twilight_label","localize":false,"shadow":false,"layer":4,"text_alignment":"left","property_bag":{"#twilight_label":""},"bindings":[]}
                    """).getAsJsonObject();
                if(kind=='a')label.addProperty("text_alignment","center");
                label.getAsJsonArray("bindings").add(collection("#form_button_text"));
                label.getAsJsonArray("bindings").add(view(payload(),"#twilight_label"));
                children.add(named("caption",label));
            }
            controls.add(named("kind_"+kind,box));
        }
        return root;
    }
    // Geyser's legacy serializer adds a leading reset. Strip it before decoding fixed ASCII fields.
    private static final String WIRE="(#form_button_text - '§r')";
    private static String slice(int begin,int end){return "(('%."+end+"s' * "+WIRE+") - ('%."+begin+"s' * "+WIRE+"))";}
    private static String payload(){return "("+WIRE+" - ('%.16s' * "+WIRE+"))";}
    private static JsonObject named(String name,JsonObject value){JsonObject j=new JsonObject();j.add(name,value);return j;}
    private static JsonObject collection(String field){JsonObject j=new JsonObject();j.addProperty("binding_type","collection");j.addProperty("binding_collection_name","form_buttons");j.addProperty("binding_name",field);j.addProperty("binding_condition","always");return j;}
    private static JsonObject view(String expr,String target){JsonObject j=new JsonObject();j.addProperty("binding_type","view");j.addProperty("source_property_name",expr);j.addProperty("target_property_name",target);j.addProperty("binding_condition","always");return j;}
}
