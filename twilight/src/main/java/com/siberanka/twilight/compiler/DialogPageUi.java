/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** One large-container screen, updated by normal slot packets. Only Twilight's reserved title selects it. */
public final class DialogPageUi {
    public static final String TITLE="[tw:live-page:2]";
    public static final int GROUP=8, TITLE_SLOT=24, ACTION_SLOT=25, SLOTS=54, W=248, H=168;
    private static final int RECORD=18;
    private DialogPageUi() {}

    public static List<String> encode(DialogPageLayout.Page page) {
        double scale=Math.min(1,Math.min((double)W/page.width(),(double)H/page.height()));
        var groups=new ArrayList<String>();
        var buf=new StringBuilder();
        for(var sprite:page.sprites()){
            int index=buf.length()/RECORD;
            String texture=sprite.texture().substring(sprite.texture().lastIndexOf('/')+1);
            if(!texture.matches("[agt][0-9]{4}")) throw new IllegalArgumentException("unknown dialog texture");
            buf.append(String.format(Locale.ROOT,"%c%03d%03d%03d%03d%s", 'A'+index,
                    Math.round((W-page.width()*scale)/2+sprite.x()*scale),
                    Math.round((H-page.height()*scale)/2+sprite.y()*scale),
                    Math.max(1,Math.round(sprite.width()*scale)),Math.max(1,Math.round(sprite.height()*scale)),texture));
            if(index+1==GROUP){groups.add(buf.toString());buf.setLength(0);}
        }
        if(!buf.isEmpty())groups.add(buf.toString());
        return List.copyOf(groups);
    }

    private static JsonObject obj(String source){return JsonParser.parseString(source).getAsJsonObject();}
    private static JsonObject ref(String name,JsonObject value){var r=new JsonObject();r.add(name,value);return r;}
    private static JsonObject view(String expression,String target){
        var v=obj("{binding_type:'view'}");v.addProperty("source_property_name",expression);v.addProperty("target_property_name",target);return v;
    }
    private static JsonObject nameBinding(){
        return obj("{binding_type:'collection',binding_collection_name:'container_items',binding_name:'#hover_text'}");
    }
    private static String slice(String src,int start,int length){
        String head="('%."+ (start+length)+"s' * "+src+")";
        return start==0?head:"("+head+" - ('%."+start+"s' * "+src+"))";
    }
    static void install(Map<String,byte[]> files){
        var old=files.get(JavaContainerUi.PATH);
        var ui=old==null?obj("{namespace:'chest'}"):obj(new String(old,StandardCharsets.UTF_8));
        var screen=ui.has("large_chest_screen")?ui.getAsJsonObject("large_chest_screen"):new JsonObject();
        screen.addProperty("$tw_page_title|default","$container_title");
        var select=new JsonObject();
        select.addProperty("requires","(not (($tw_page_title - '"+TITLE+"') = $tw_page_title))");
        select.addProperty("$screen_content","chest.tw_live_dialog");
        if(screen.has("variables"))screen.getAsJsonArray("variables").add(select);
        else {
            var patch=obj("{array_name:'variables',operation:'insert_back',value:[]}");
            patch.getAsJsonArray("value").add(select);
            var mods=screen.has("modifications")?screen.getAsJsonArray("modifications"):new JsonArray();
            mods.add(patch);screen.add("modifications",mods);
        }
        ui.add("large_chest_screen",screen);
        var root=obj("""
            {type:'collection_panel',collection_name:'container_items',controls:[
              {shade:{type:'image',texture:'textures/twilight/dialog_ui/shade',size:['100%','100%'],keep_ratio:false}},
              {'close@common.close_button':{anchor_from:'top_right',anchor_to:'top_right',offset:[-4,4],layer:10}},
              {'title@chest.tw_page_label':{collection_index:24,anchor_from:'top_middle',anchor_to:'top_middle',offset:[0,5],size:[230,14]}},
              {'scroll@common.scrolling_panel':{size:['100% - 6px','100% - 22px'],offset:[0,20],anchor_from:'top_middle',
                anchor_to:'top_middle',$show_background:false,$scrolling_content:'chest.tw_page_content',
                $scroll_size:[5,'100% - 4px'],$scrolling_pane_size:['100% - 4px','100% - 2px'],$scrolling_pane_offset:[2,0]}}]}
            """);
        ui.add("tw_live_dialog",root);
        var label=obj("{type:'label',text:'#text',localize:false,shadow:true,text_alignment:'center',layer:4,bindings:[]}");
        label.getAsJsonArray("bindings").add(nameBinding());
        label.getAsJsonArray("bindings").add(view("(#hover_text - '[tw:caption]')","#text"));
        label.getAsJsonArray("bindings").add(view("(not ((#hover_text - '[tw:caption]') = #hover_text))","#visible"));
        ui.add("tw_page_label",label);
        var content=obj("{type:'stack_panel',orientation:'vertical',size:['100%','100%c'],controls:[]}");
        var controls=content.getAsJsonArray("controls");
        var canvas=obj("{type:'collection_panel',collection_name:'container_items',size:[248,168],controls:[]}");
        var layers=canvas.getAsJsonArray("controls");
        for(int index=0;index<GROUP;index++){
            var image=obj("{type:'image',texture:'#texture',size:[1,1],anchor_from:'top_left',anchor_to:'top_left',use_anchored_offset:true,keep_ratio:false,bindings:[]}");
            var bindings=image.getAsJsonArray("bindings");
            bindings.add(nameBinding());
            bindings.add(view("(((#hover_text - '§r') - '§f') - '§o')","#tw_raw"));
            bindings.add(view(slice("#tw_raw",index*RECORD,RECORD),"#tw_rec"));
            bindings.add(view("("+slice("#tw_rec",0,1)+" = '"+(char)('A'+index)+"')","#visible"));
            bindings.add(view("('textures/twilight/dialog/' + "+slice("#tw_rec",13,5)+")","#texture"));
            String[] props={"#anchored_offset_value_x","#anchored_offset_value_y","#size_binding_x_absolute","#size_binding_y_absolute"};
            var bag=new JsonObject();
            for(int field=0;field<props.length;field++){
                bag.addProperty(props[field],0.0);
                bindings.add(view("(0.0 + "+slice("#tw_rec",1+field*3,3)+")",props[field]));
            }
            image.add("property_bag",bag);ui.add("tw_glyph_"+index,image);
        }
        for(int i=0;i<DialogPageLayout.LIMIT;i++){
            var instance=new JsonObject();
            instance.addProperty("layer",i+1);
            instance.addProperty("collection_index",i/GROUP);
            layers.add(ref("sprite_"+i+"@chest.tw_glyph_"+(i%GROUP),instance));
        }
        controls.add(ref("art",canvas));
        // Fixed collection indices attach genuine vanilla container input to each server-owned button.
        for(int slot=ACTION_SLOT;slot<SLOTS;slot+=2){
            var row=obj("{type:'collection_panel',collection_name:'container_items',size:[248,22],controls:[]}");
            for(int col=0;col<2 && slot+col<SLOTS;col++){
                var button=obj("""
                    {type:'panel',size:[121,20],bindings:[],controls:[
                      {background:{type:'image',texture:'textures/twilight/dialog_ui/button',size:['100%','100%'],keep_ratio:false}},
                      {'caption@chest.tw_page_label':{size:['100% - 4px',16],font_scale_factor:0.85}},
                      {'click@common.container_slot_button_prototype':{$item_collection_name:'container_items',size:['100%','100%'],layer:5}}]}
                    """);
                button.addProperty("collection_index",slot+col);
                button.add("offset",JsonParser.parseString(col==0?"[-62,0]":"[62,0]"));
                button.getAsJsonArray("bindings").add(nameBinding());
                button.getAsJsonArray("bindings").add(view("(not (#hover_text = ''))","#visible"));
                row.getAsJsonArray("controls").add(ref("button_"+col,button));
            }
            var wrapper=obj("{type:'collection_panel',collection_name:'container_items',size:[248,22],controls:[]}");
            row.addProperty("collection_index",slot);
            var visible=new JsonArray();visible.add(nameBinding());visible.add(view("(not (#hover_text = ''))","#visible"));
            row.add("bindings",visible);
            wrapper.getAsJsonArray("controls").add(ref("slots",row));
            controls.add(ref("row_"+slot,wrapper));
        }
        ui.add("tw_page_content",content);
        files.put(JavaContainerUi.PATH,BedrockPackCompiler.jsonBytes(ui));
    }
}
