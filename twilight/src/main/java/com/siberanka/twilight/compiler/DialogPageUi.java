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
    public static final String HIT_PREFIX="[tw:hit]";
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

    /** Only expose a positioned slot when one action has a single rectangular
     * region, without an overlapping second action. Otherwise retain its button. */
    public static Map<org.cloudburstmc.nbt.NbtMap,String> encodeHits(DialogPageLayout.ResolvedPage resolved){
        var page=resolved.page();
        if(page==null)return Map.of();
        double scale=Math.min(1,Math.min((double)W/page.width(),(double)H/page.height()));
        record Rect(int x,int y,int w,int h){
            boolean intersects(Rect other){return x<other.x+other.w && x+w>other.x && y<other.y+other.h && y+h>other.y;}
        }
        var regions=new LinkedHashMap<org.cloudburstmc.nbt.NbtMap,List<Rect>>();
        var invalid=new HashSet<org.cloudburstmc.nbt.NbtMap>();
        for(var hit:resolved.hitRegions()){
            int x=(int)Math.round((W-page.width()*scale)/2+hit.x()*scale);
            int y=(int)Math.round((H-page.height()*scale)/2+hit.y()*scale);
            int w=Math.max(1,(int)Math.round(hit.width()*scale));
            int h=Math.max(1,(int)Math.round(hit.height()*scale));
            if(x<0||y<0||x+w>W||y+h>H){invalid.add(hit.button());continue;}
            regions.computeIfAbsent(hit.button(),ignored->new ArrayList<>()).add(new Rect(x,y,w,h));
        }
        var encoded=new LinkedHashMap<org.cloudburstmc.nbt.NbtMap,String>();
        for(var entry:regions.entrySet()){
            if(invalid.contains(entry.getKey()))continue;
            var rectangles=entry.getValue();
            int x=rectangles.stream().mapToInt(Rect::x).min().orElseThrow();
            int y=rectangles.stream().mapToInt(Rect::y).min().orElseThrow();
            int right=rectangles.stream().mapToInt(r->r.x+r.w).max().orElseThrow();
            int bottom=rectangles.stream().mapToInt(r->r.y+r.h).max().orElseThrow();
            var bounds=new Rect(x,y,right-x,bottom-y);
            var coverage=new BitSet(W*H);
            for(var r:rectangles)for(int row=r.y;row<r.y+r.h;row++)coverage.set(row*W+r.x,row*W+r.x+r.w);
            if(coverage.cardinality()!=bounds.w*bounds.h)continue;
            boolean overlap=regions.entrySet().stream().anyMatch(other->!other.getKey().equals(entry.getKey())
                    &&other.getValue().stream().anyMatch(bounds::intersects));
            if(!overlap)encoded.put(entry.getKey(),HIT_PREFIX+String.format(Locale.ROOT,"%03d%03d%03d%03d",x,y,bounds.w,bounds.h));
        }
        return Map.copyOf(encoded);
    }

    private static JsonObject obj(String source){return JsonParser.parseString(source).getAsJsonObject();}
    private static JsonObject ref(String name,JsonObject value){var r=new JsonObject();r.add(name,value);return r;}
    private static JsonObject view(String expression,String target){
        var v=obj("{binding_type:'view'}");v.addProperty("source_property_name",expression);v.addProperty("target_property_name",target);return v;
    }
    private static JsonObject nameBinding(){
        return obj("{binding_type:'collection',binding_collection_name:'container_items',binding_name:'#hover_text'}");
    }
    // Decode directly from the collection binding. The client must not depend
    // on evaluation ordering of undeclared intermediate view properties.
    private static final String RAW="(((#hover_text - '§r') - '§f') - '§o')";
    private static String slice(String src,int start,int length){
        String head="('%."+ (start+length)+"s' * "+src+")";
        return start==0?head:"("+head+" - ('%."+start+"s' * "+src+"))";
    }
    static void install(Map<String,byte[]> files){install(files,false);}
    static void install(Map<String,byte[]> files,boolean hitTargets){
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
        var content=obj("{type:'stack_panel',orientation:'vertical',size:[248,'100%c'],anchor_from:'top_middle',anchor_to:'top_middle',controls:[]}");
        var controls=content.getAsJsonArray("controls");
        var canvas=obj("{type:'collection_panel',collection_name:'container_items',size:[248,168],anchor_from:'top_middle',anchor_to:'top_middle',controls:[]}");
        var layers=canvas.getAsJsonArray("controls");
        for(int index=0;index<GROUP;index++){
            var image=obj("{type:'image',size:[1,1],anchor_from:'top_left',anchor_to:'top_left',use_anchored_offset:true,keep_ratio:false,bindings:[]}");
            var bindings=image.getAsJsonArray("bindings");
            bindings.add(nameBinding());
            int base=index*RECORD;
            bindings.add(view("("+slice(RAW,base,1)+" = '"+(char)('A'+index)+"')","#visible"));
            bindings.add(view("('textures/twilight/dialog/' + "+slice(RAW,base+13,5)+")","#texture"));
            String[] props={"#anchored_offset_value_x","#anchored_offset_value_y","#size_binding_x_absolute","#size_binding_y_absolute"};
            var bag=new JsonObject();
            bag.addProperty("#texture","textures/twilight/dialog_ui/shade");
            for(int field=0;field<props.length;field++){
                bag.addProperty(props[field],1.0);
                bindings.add(view(slice(RAW,base+1+field*3,3),props[field]));
            }
            image.add("property_bag",bag);ui.add("tw_glyph_"+index,image);
        }
        for(int i=0;i<DialogPageLayout.LIMIT;i++){
            var instance=new JsonObject();
            instance.addProperty("layer",i+1);
            instance.addProperty("collection_index",i/GROUP);
            layers.add(ref("sprite_"+i+"@chest.tw_glyph_"+(i%GROUP),instance));
        }
        // Official container button prototype, with a distinct source slot for
        // each candidate region. Keep a footer route until client input is verified.
        if(hitTargets){
        var target=obj("{type:'panel',size:[1,1],anchor_from:'top_left',anchor_to:'top_left',use_anchored_offset:true,bindings:[],controls:[{'click@common.container_slot_button_prototype':{$item_collection_name:'container_items',size:['100%','100%'],layer:1}}]}");
        var hitBindings=target.getAsJsonArray("bindings");
        hitBindings.add(nameBinding());
        hitBindings.add(view("("+slice(RAW,0,HIT_PREFIX.length())+" = '"+HIT_PREFIX+"')","#visible"));
        var hitBag=new JsonObject();
        String[] hitProps={"#anchored_offset_value_x","#anchored_offset_value_y","#size_binding_x_absolute","#size_binding_y_absolute"};
        for(int i=0;i<hitProps.length;i++){
            hitBag.addProperty(hitProps[i],1.0);
            hitBindings.add(view(slice(RAW,HIT_PREFIX.length()+i*3,3),hitProps[i]));
        }
        target.add("property_bag",hitBag);
        ui.add("tw_art_hit",target);
        for(int slot=ACTION_SLOT;slot<SLOTS;slot++){
            var instance=new JsonObject();
            instance.addProperty("collection_index",slot);
            instance.addProperty("layer",DialogPageLayout.LIMIT+slot);
            var hitChildren=target.getAsJsonArray("controls").deepCopy();
            hitChildren.get(0).getAsJsonObject().getAsJsonObject("click@common.container_slot_button_prototype").addProperty("collection_index",slot);
            instance.add("controls",hitChildren);
            layers.add(ref("hit_"+slot+"@chest.tw_art_hit",instance));
        }
        }
        controls.add(ref("art",canvas));
        // Fixed collection indices attach genuine vanilla container input to each server-owned button.
        for(int slot=ACTION_SLOT;slot<SLOTS;slot+=2){
            var row=obj("{type:'collection_panel',collection_name:'container_items',size:[248,22],anchor_from:'top_middle',anchor_to:'top_middle',controls:[]}");
            for(int col=0;col<2 && slot+col<SLOTS;col++){
                var button=obj("""
                    {type:'panel',size:[121,20],anchor_from:'center',anchor_to:'center',bindings:[],controls:[
                      {background:{type:'image',texture:'textures/twilight/dialog_ui/button',size:['100%','100%'],keep_ratio:false}},
                      {'caption@chest.tw_page_label':{size:['100% - 4px',16],font_scale_factor:0.85}},
                      {'click@common.container_slot_button_prototype':{$item_collection_name:'container_items',size:['100%','100%'],layer:5}}]}
                    """);
                button.addProperty("collection_index",slot+col);
                for(var child:button.getAsJsonArray("controls")){
                    var control=child.getAsJsonObject();
                    if(control.has("click@common.container_slot_button_prototype"))
                        control.getAsJsonObject("click@common.container_slot_button_prototype").addProperty("collection_index",slot+col);
                    if(control.has("caption@chest.tw_page_label"))
                        control.getAsJsonObject("caption@chest.tw_page_label").addProperty("collection_index",slot+col);
                }
                button.add("offset",JsonParser.parseString(col==0?"[-62,0]":"[62,0]"));
                button.getAsJsonArray("bindings").add(nameBinding());
                button.getAsJsonArray("bindings").add(view(hitTargets?"(not ((#hover_text - '[tw:caption]') = #hover_text))":"(not (#hover_text = ''))","#visible"));
                row.getAsJsonArray("controls").add(ref("button_"+col,button));
            }
            var wrapper=obj("{type:'collection_panel',collection_name:'container_items',size:[248,22],anchor_from:'top_middle',anchor_to:'top_middle',controls:[]}");
            row.addProperty("collection_index",slot);
            var visible=new JsonArray();visible.add(nameBinding());visible.add(view(hitTargets?"(not ((#hover_text - '[tw:caption]') = #hover_text))":"(not (#hover_text = ''))","#visible"));
            row.add("bindings",visible);
            wrapper.getAsJsonArray("controls").add(ref("slots",row));
            controls.add(ref("row_"+slot,wrapper));
        }
        ui.add("tw_page_content",content);
        files.put(JavaContainerUi.PATH,BedrockPackCompiler.jsonBytes(ui));
    }
}
