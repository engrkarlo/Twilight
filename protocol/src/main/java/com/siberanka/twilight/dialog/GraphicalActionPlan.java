/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import java.util.*;

/** The actual Java actions in presentation order; no client-created commands. */
public record GraphicalActionPlan(List<NbtMap> buttons,int cancelIndex) {
    public GraphicalActionPlan { buttons=List.copyOf(buttons); }

    public static GraphicalActionPlan resolve(NbtMap original,List<NbtMap> artworkActions){
        var buttons=new ArrayList<NbtMap>();
        String type=original.getString("type");
        if(type.startsWith("minecraft:"))type=type.substring(10);
        int cancel=-1;
        switch(type){
            case "multi_action" -> {
                buttons.addAll(original.getList("actions",NbtType.COMPOUND));
                buttons.addAll(artworkActions);
                Object exit=original.get("exit_action");
                if(exit!=null){
                    if(!(exit instanceof NbtMap button))return null;
                    cancel=buttons.size();buttons.add(button);
                }
            }
            case "notice" -> {
                Object action=original.get("action");
                if(action==null)action=NbtMap.builder().putCompound("label",
                        NbtMap.builder().putString("translate","gui.ok").build()).build();
                if(!(action instanceof NbtMap button))return null;
                buttons.add(button);cancel=0;buttons.addAll(artworkActions);
            }
            case "confirmation" -> {
                if(!(original.get("yes") instanceof NbtMap yes) || !(original.get("no") instanceof NbtMap no))return null;
                buttons.add(yes);buttons.add(no);cancel=1;buttons.addAll(artworkActions);
            }
            default -> {return null;}
        }
        return new GraphicalActionPlan(buttons,cancel);
    }
}
