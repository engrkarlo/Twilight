package com.siberanka.twilight.compiler;

import com.google.gson.*;
import com.siberanka.twilight.source.ResourceIndex;
import java.util.*;
import java.util.regex.Pattern;

/** Bounded candidate discovery for literal ordered registration functions.
 * No datapack commands run; only exact runtime matches may be displayed. */
final class DialogPageOrder {
    private static final Pattern ROOT=Pattern.compile("(?m)^scoreboard players set (\\$[\\w.-]+) ([\\w.-]+) 1\\s*$");
    private static final Pattern REGISTER=Pattern.compile("(?m)^execute store result storage \\S+ register\\.page_number int 1 run scoreboard players get (\\S+) (\\S+)\\s*$");
    private static final Pattern DIALOG=Pattern.compile("(?m)^data modify storage \\S+ register\\.dialog_function set value \"([a-z0-9_.-]+:[a-z0-9_./-]+)\"\\s*$");
    private static final Pattern CALL=Pattern.compile("(?m)^function (#?[a-z0-9_.-]+:[a-z0-9_./-]+)\\s*$");
    private static final Pattern STATE=Pattern.compile("if score \\S+ \\S+ >= (\\$[\\w.-]+) \\S+.*?data modify storage \\S+ [\\w.-]+\\.([\\w-]+) set value \"active\"");
    private static final Pattern SECTION=Pattern.compile("(?m)^scoreboard players operation (\\$[\\w.-]+) \\S+ = (\\$[\\w.-]+) \\S+\\s*$");
    private static final Pattern OFFSET=Pattern.compile("execute store result storage \\S+ [\\w.-]+\\.current_page int 1 run scoreboard players remove \\S+ \\S+ 1(?:\\s|$)");
    record Page(int number,String activeState){}
    static Map<String,Page> discover(ResourceIndex index,Map<String,String> functions,List<String> notices){
        Map<String,Page> pages=new LinkedHashMap<>();
        for(var root:functions.entrySet()){
            if(!root.getKey().endsWith("/register_pages.mcfunction"))continue;
            String scope=root.getKey().substring(0,root.getKey().lastIndexOf('/')+1);
            if(!OFFSET.matcher(functions.getOrDefault(scope+"open.mcfunction","")).find())continue;
            var counter=ROOT.matcher(root.getValue());if(!counter.find())continue;
            Map<String,String> states=new HashMap<>();
            var state=STATE.matcher(functions.getOrDefault(scope+"set_section_states.mcfunction",""));
            while(state.find())states.put(state.group(1),state.group(2));
            var walker=new Walker(index,functions,counter.group(1),counter.group(2),states);
            var calls=CALL.matcher(root.getValue());while(calls.find())walker.visit(calls.group(1),0);
            if(!walker.truncated){
                pages.putAll(walker.pages);
                if(!walker.pages.isEmpty())notices.add("ordered dialog page candidates "+scope+": "+walker.pages.size());
            }
        }
        return pages;
    }
    private static final class Walker{
        final ResourceIndex index;final Map<String,String> functions;final String counter,objective;
        final Map<String,String> states;final Map<String,Page> pages=new LinkedHashMap<>();
        final Set<String> visiting=new HashSet<>();
        int number,visits;String activeState;boolean truncated;
        Walker(ResourceIndex index,Map<String,String> functions,String counter,String objective,Map<String,String> states){
            this.index=index;this.functions=functions;this.counter=counter;this.objective=objective;this.states=states;
        }
        void visit(String id,int depth){
            if(truncated)return;
            if(depth>24||++visits>4096||!visiting.add(id)){truncated=true;return;}
            try{
                boolean tag=id.startsWith("#");String[] ref=(tag?id.substring(1):id).split(":",2);
                if(ref.length!=2||!ref[0].matches("[a-z0-9_.-]+")||!ref[1].matches("[a-z0-9_./-]+")||ref[1].contains(".."))return;
                String prefix="data/"+ref[0]+"/";
                if(tag){
                    var asset=index.find(prefix+"tags/function/"+ref[1]+".json").orElse(null);
                    if(asset==null)return;
                    if(asset.size()>128_000){truncated=true;return;}
                    var values=JsonParser.parseString(asset.readUtf8()).getAsJsonObject().getAsJsonArray("values");
                    if(values==null)return;
                    for(var value:values)visit(value.isJsonPrimitive()?value.getAsString():value.getAsJsonObject().get("id").getAsString(),depth+1);
                    return;
                }
                String text=functions.get(prefix+"function/"+ref[1]+".mcfunction");if(text==null)return;
                var registration=REGISTER.matcher(text);
                if(registration.find()&&registration.group(1).equals(counter)&&registration.group(2).equals(objective)){
                    var section=SECTION.matcher(text);
                    while(section.find())if(section.group(2).equals(counter)&&states.containsKey(section.group(1)))activeState=states.get(section.group(1));
                    var dialog=DIALOG.matcher(text);
                    if(dialog.find()){
                        String[] target=dialog.group(1).split(":",2);
                        pages.put("data/"+target[0]+"/function/"+target[1]+".mcfunction",new Page(number,activeState));
                    }
                    if(++number>4096){truncated=true;return;}
                }
                var calls=CALL.matcher(text);while(calls.find())visit(calls.group(1),depth+1);
            }catch(Exception invalid){truncated=true;}
            finally{visiting.remove(id);}
        }
    }
}
