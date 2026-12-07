/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.util.*;

/** Opt-in, memory-only test cache. No commands, player identifiers, NBT or disk writes.
 * A conversion snapshots candidates; an existing client pack is never mutated. */
public final class SceneLearning {
    private static final int MAX=64, MAX_CHARS=2048;
    private final Map<String,List<GraphicalBody.Run>> observed=new LinkedHashMap<>();
    public synchronized boolean observe(List<GraphicalBody.Run> runs){
        if(runs.isEmpty()||runs.size()>256||runs.stream().mapToInt(r->r.text().length()).sum()>MAX_CHARS
                ||runs.stream().allMatch(r->r.font().equals("minecraft:default")))return false;
        String key=GraphicalBody.key(runs);
        if(observed.containsKey(key)||observed.size()>=MAX)return false;
        observed.put(key,List.copyOf(runs));return true;
    }
    public synchronized List<List<GraphicalBody.Run>> snapshot(){return List.copyOf(observed.values());}
    public synchronized void clear(){observed.clear();}
}
