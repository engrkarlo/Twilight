/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Bounded, immutable lab scene data. No coordinates or actions encoded in labels. */
record DynamicScreen(String heading, List<Entry> entries, int page, int detail) {
    static final int PAGE_SIZE=4;
    enum Mode { GRAPHICAL, FRAMED, NATIVE }
    record Entry(String label,String image,String description) {
        Entry {
            Objects.requireNonNull(label);
            Objects.requireNonNull(description);
            if(label.isBlank()||label.length()>16||label.contains("\n")||description.length()>100)
                throw new IllegalArgumentException("Invalid entry text");
            if(image!=null&&!image.matches("textures/[a-zA-Z0-9_/-]+"))
                throw new IllegalArgumentException("Invalid local texture path");
        }
    }
    DynamicScreen {
        Objects.requireNonNull(heading);
        entries=List.copyOf(entries);
        if(heading.isBlank()||heading.length()>30||heading.contains("\n")||entries.size()>512)
            throw new IllegalArgumentException("Invalid catalog");
        if(page<0||page>=Math.max(1,(entries.size()+PAGE_SIZE-1)/PAGE_SIZE)
                ||detail< -1||detail>=entries.size()||(detail>=0&&detail/PAGE_SIZE!=page))
            throw new IllegalArgumentException("Invalid screen state");
    }
    static DynamicScreen fixture(UUID uuid,String variant) {
        String[] names={"Tomato","Cornbread","Fried Rice","Carrot Cake","Apple Pie","Pizza","Spring Salad","Tomato Soup"};
        var items=new ArrayList<Entry>();
        for(int i=0;i<names.length;i++)
            items.add(new Entry(names[i],"textures/dialog_lab_p"+(i<4?3:4)+"/icon"+i,
                    "Lab preview only; no recipe ingredients loaded."));
        java.util.Collections.rotate(items,Math.floorMod(uuid.hashCode(),items.size()));
        if(variant.equals("empty"))items.clear();
        else if(variant.equals("alt"))items=new ArrayList<>(items.subList(0,6));
        else items.add(new Entry("Notes",null,"Text-only entry; no icon required."));
        return new DynamicScreen(variant.equals("alt")?"Kitchen selection":variant.equals("empty")?"Empty catalog":"The Craft of Cooking",items,0,-1);
    }
    int pages(){return Math.max(1,(entries.size()+PAGE_SIZE-1)/PAGE_SIZE);}
    int count(){return Math.min(PAGE_SIZE,entries.size()-page*PAGE_SIZE);}
    String title(Mode mode){
        if(mode==Mode.NATIVE)return "Twilight Lab P5 Native";
        return "Twilight Lab P5 "+(mode==Mode.FRAMED?"Safe ":"")+(detail>=0?"Detail":"Grid "+count());
    }
    String content(){
        if(detail>=0){var e=entries.get(detail);return e.label()+"\n\n"+e.description();}
        return heading+"\n"+(page+1)+" / "+pages()+(entries.isEmpty()?" — Empty":"");
    }
    List<RuntimeFormAccess.Button> buttons(){
        var result=new ArrayList<RuntimeFormAccess.Button>();
        if(detail>=0){
            result.add(new RuntimeFormAccess.Button("Back",null));
            result.add(new RuntimeFormAccess.Button("Done",null));
        }else{
            for(int i=0;i<count();i++){var e=entries.get(page*PAGE_SIZE+i);result.add(new RuntimeFormAccess.Button(e.label(),e.image()));}
            result.add(new RuntimeFormAccess.Button("<",null));
            result.add(new RuntimeFormAccess.Button(">",null));
            result.add(new RuntimeFormAccess.Button("Done",null));
        }
        return List.copyOf(result);
    }
    DynamicScreen select(int index){
        if(index<0||index>=buttons().size())throw new IllegalArgumentException("Invalid response index");
        if(detail>=0)return index==0?new DynamicScreen(heading,entries,page,-1):null;
        int n=count();
        if(index<n)return new DynamicScreen(heading,entries,page,page*PAGE_SIZE+index);
        if(index==n+2)return null;
        return new DynamicScreen(heading,entries,Math.floorMod(page+(index==n?-1:1),pages()),-1);
    }
}
