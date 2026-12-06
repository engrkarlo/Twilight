/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import java.util.*;

/**
 * Encode graphical slots as ordinary Java dialog actions so every Geyser version
 * retains its own native action parser, permissions, inputs and dialog lifecycle.
 */
public final class DialogPacketEncoder {
    private DialogPacketEncoder(){}
    public static NbtMap encode(NbtMap raw,DialogScene.Page page){
        List<NbtMap> originals=new ArrayList<>(raw.getList("actions",NbtType.COMPOUND));
        if(originals.isEmpty()&&raw.get("action") instanceof NbtMap a)originals.add(a);
        NbtMap exit=raw.get("exit_action") instanceof NbtMap e?e:null;
        // The native manager appends the exit action as its own response slot.
        // Do not include it a second time in the regular actions collection.
        NbtMap base=encodePage(raw,page,originals,exit,null);
        return encodePage(raw,page,originals,exit,base);
    }
    private static NbtMap encodePage(NbtMap raw,DialogScene.Page page,List<NbtMap> originals,NbtMap exit,NbtMap back){
        List<NbtMap> actions=new ArrayList<>();
        NbtMap encodedExit=null;
        int hoverCount=0;
        for(var c:page.cells()){
            NbtMap action=null;
            DialogScene.Cell cell=c;
            if(c.originalButton()>=0){
                NbtMap original=c.originalButton()==originals.size()?exit:originals.get(c.originalButton());
                if(original==null)throw new IllegalArgumentException("unknown dialog footer action");
                if(original.get("action") instanceof NbtMap a)action=a;
            }else if(c.action()!=null){
                var a=c.action();
                String type=a.get("type").getAsString();
                var builder=NbtMap.builder().putString("type",type);
                if(type.equals("run_command"))builder.putString("command",a.get("command").getAsString());
                else if(type.equals("open_url"))builder.putString("url",a.get("url").getAsString());
                else throw new IllegalArgumentException("unsupported body action");
                action=builder.build();
            }else if(c.tooltip()!=null){
                // A native detail dialog may return to the same page once.
                // The return page intentionally omits hover-only actions, so
                // nested dialogs do not grow recursively or duplicate unbounded data.
                if(back!=null&&hoverCount++<8&&!c.tooltip().isBlank()){
                    NbtMap backButton=NbtMap.builder().putString("label","Back")
                        .putCompound("action",NbtMap.builder().putString("type","show_dialog").putCompound("dialog",back).build()).build();
                    NbtMap detail=NbtMap.builder().putString("type","notice").putString("title","Details")
                        .putCompound("body",NbtMap.builder().putString("type","plain_message").putString("contents",c.tooltip()).build())
                        .putBoolean("can_close_with_escape",false).putString("after_action","close").putCompound("action",backButton).build();
                    action=NbtMap.builder().putString("type","show_dialog").putCompound("dialog",detail).build();
                }else cell=new DialogScene.Cell(c.x(),c.y(),c.width(),c.height(),c.texture(),c.text(),null,null,-1);
            }
            var button=NbtMap.builder().putString("label",cell.wire());
            if(action!=null)button.putCompound("action",action);
            NbtMap encoded=button.build();
            if(c.originalButton()>=0&&c.originalButton()==originals.size())encodedExit=encoded;
            else actions.add(encoded);
        }
        var result=NbtMap.builder().putString("type","multi_action").putString("title",DialogScene.TITLE)
                .putString("after_action",raw.getString("after_action","close"))
                .putBoolean("can_close_with_escape",raw.getBoolean("can_close_with_escape",true))
                .putList("actions",NbtType.COMPOUND,actions);
        if(encodedExit!=null)result.putCompound("exit_action",encodedExit);
        return result.build();
    }
}
