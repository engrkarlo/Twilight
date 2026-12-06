/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.source;

import java.util.*;
import java.util.regex.Pattern;

/** Reads bounded literal SNBT item-stack components without executing commands.
 * Nested names, profiles, arrays and quoted braces cannot terminate the scan early.
 */
final class LiteralItemStacks {
    private static final Pattern START=Pattern.compile("\\{\\s*[\"']?id[\"']?\\s*:\\s*[\"']?((?:minecraft:)?[a-z0-9_]+)[\"']?\\s*,\\s*(?:[\"']?count[\"']?\\s*:\\s*\\d+[bBsS]?\\s*,\\s*)?[\"']?components[\"']?\\s*:\\s*\\{");
    private static final Pattern MODEL=Pattern.compile("\\s*[\"']?(?:minecraft:)?item_model[\"']?\\s*:\\s*[\"']?((?:[a-z0-9_.-]+:[a-z0-9_./-]+)|\\$\\(model\\))[\"']?\\s*");
    record Stack(String base,String model){}
    private LiteralItemStacks(){}
    static List<Stack> find(String line){
        List<Stack> out=new ArrayList<>();
        var m=START.matcher(line);
        while(m.find()&&out.size()<128){
            int start=m.end(), depth=0,field=start;
            char quote=0;boolean escape=false;
            for(int i=start;i<line.length()&&i-start<65536;i++){
                char ch=line.charAt(i);
                if(quote!=0){
                    if(escape)escape=false;
                    else if(ch=='\\')escape=true;
                    else if(ch==quote)quote=0;
                    continue;
                }
                if(ch=='"'||ch=='\''){quote=ch;continue;}
                if(ch=='{'||ch=='['){depth++;continue;}
                if(ch=='}'||ch==']'){
                    if(depth>0){depth--;continue;}
                    if(ch=='}'){
                        add(out,m.group(1),line.substring(field,i));
                    }
                    break;
                }
                if(ch==','&&depth==0){
                    add(out,m.group(1),line.substring(field,i));field=i+1;
                }
            }
        }
        return out;
    }
    private static void add(List<Stack> out,String base,String field){
        var m=MODEL.matcher(field);
        if(m.matches())out.add(new Stack(base,m.group(1)));
    }
}
