/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.util.ArrayList;
import java.util.List;

/** Static Phase 4 fixture; not a datapack recipe interpreter. */
record BookScreen(int page,int recipe) {
    static final List<String> NAMES=List.of("Tomato","Cornbread","Fried Rice","Carrot Cake",
            "Apple Pie","Pizza","Spring Salad","Tomato Soup");
    BookScreen {
        if(page<0||page>1||recipe< -1||recipe>=NAMES.size()||
                (recipe>=0&&recipe/4!=page))throw new IllegalArgumentException("Invalid book state");
    }
    static BookScreen first(){return new BookScreen(0,-1);}
    String title(boolean framed){
        return "Twilight Lab P4 "+(framed?"Safe ":"")+(recipe<0?"Page "+(page+1):"Detail "+recipe);
    }
    String content(){
        return recipe<0?"The Craft of Cooking - page "+(page+1)+" / 2":
                NAMES.get(recipe)+" - recipe preview. Ingredients not loaded (lab fixture).";
    }
    List<String> labels(){
        if(recipe>=0)return List.of("Back","Done");
        var result=new ArrayList<>(NAMES.subList(page*4,page*4+4));
        result.addAll(List.of("Previous","Next","Done"));
        return List.copyOf(result);
    }
    BookScreen select(int index){
        if(index<0||index>=labels().size())throw new IllegalArgumentException("Invalid form index");
        if(recipe>=0)return index==0?new BookScreen(page,-1):null;
        return switch(index){
            case 0,1,2,3 -> new BookScreen(page,page*4+index);
            case 4,5 -> new BookScreen(1-page,-1); // Two pages, wrap in both directions.
            case 6 -> null;
            default -> throw new IllegalArgumentException("Invalid form index");
        };
    }
}
