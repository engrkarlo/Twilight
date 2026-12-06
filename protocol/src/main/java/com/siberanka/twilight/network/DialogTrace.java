/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.network;

import java.util.WeakHashMap;
import java.util.function.Consumer;

/** Temporary opt-in diagnostics. No packet mutation, response payloads, names or account IDs. */
public final class DialogTrace {
    private DialogTrace(){}
    private static volatile Consumer<String> sink;
    private static final WeakHashMap<Object,Window> sessions=new WeakHashMap<>();
    private static long globalStart;
    private static int globalCount;
    private static final class Window { long start; int count; }
    public static synchronized void configure(Consumer<String> output){
        sink=output;sessions.clear();globalStart=0;globalCount=0;
    }
    public static boolean enabled(){return sink!=null;}
    public static synchronized void log(Object session,String event){
        Consumer<String> output=sink;
        if(output==null||session==null)return;
        long now=System.currentTimeMillis();
        if(now-globalStart>=60_000){globalStart=now;globalCount=0;}
        if(globalCount>=2000)return;
        Window window=sessions.computeIfAbsent(session,k->new Window());
        if(now-window.start>=60_000){window.start=now;window.count=0;}
        if(window.count>=251)return;
        String safe=event.replace('\n',' ').replace('\r',' ');
        if(safe.length()>600)safe=safe.substring(0,600);
        if(window.count++==250)safe="rate limit reached; further events omitted until next minute";
        globalCount++;
        try{output.accept("DialogTrace t="+now+" sid="+Integer.toHexString(System.identityHashCode(session))+" "+safe);}
        catch(RuntimeException ignored){}
    }
}
