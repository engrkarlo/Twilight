/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.geyser.api.GeyserApi;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/** Isolated Phase 4 navigation; only the developer fixture uses this class. */
public final class CookbookLab {
    private static final ConcurrentHashMap<UUID,Session> ACTIVE=new ConcurrentHashMap<>();
    private record Session(JavaPlugin plugin,UUID uuid,Object connection,boolean framed){}
    private CookbookLab(){}
    public static void cancel(UUID uuid){ACTIVE.remove(uuid);}
    public static void cancelAll(){ACTIVE.clear();}
    private static boolean active(Session s){return ACTIVE.get(s.uuid())==s;}
    private static void finish(Session s){ACTIVE.computeIfPresent(s.uuid(),(k,current)->current==s?null:current);}

    public static String start(JavaPlugin plugin,UUID uuid,boolean framed){
        var connection=GeyserApi.api().connectionByUuid(uuid);
        if(connection==null)return "This command requires a connected local Bedrock player.";
        var s=new Session(plugin,uuid,connection,framed);
        ACTIVE.put(uuid,s);
        try{
            if(!show(s,BookScreen.first())){finish(s);return "Geyser rejected the cookbook request.";}
            // Bound abandoned lab sessions without scheduling a timeout per page.
            plugin.getServer().getScheduler().runTaskLater(plugin,()->finish(s),20L*600);
            return null;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            finish(s);
            throw new IllegalStateException("Cookbook lab could not open",failure);
        }
    }
    private static boolean show(Session s,BookScreen screen) throws ReflectiveOperationException{
        var api=GeyserApi.api();
        var connection=api.connectionByUuid(s.uuid());
        if(!active(s)||connection==null||connection!=s.connection())return false;
        var log=s.plugin().getLogger();
        var labels=screen.labels();
        var buttons=labels.stream().map(label->new RuntimeFormAccess.Button(label,null)).toList();
        var handled=new AtomicBoolean();
        boolean accepted=RuntimeFormAccess.sendButtons(GeyserApi.class,api,s.uuid(),screen.title(s.framed()),
                screen.content(),buttons,index->{
            if(!handled.compareAndSet(false,true)||!active(s))return;
            if(index<0||index>=labels.size()){
                finish(s);log.warning("[CookbookLab] invalid index="+index);return;
            }
            log.info("[CookbookLab] "+screen.title(s.framed())+" response index="+index+" label="+labels.get(index));
            var next=screen.select(index);
            if(next==null){finish(s);return;}
            // Never reopen a form inside its own response callback; allow dismissal first.
            try{
                s.plugin().getServer().getScheduler().runTaskLater(s.plugin(),()->{
                    if(!active(s))return;
                    var player=s.plugin().getServer().getPlayer(s.uuid());
                    if(player==null||!player.isOnline()||!s.plugin().getConfig().getBoolean("dialogs.lab-enabled",false)){
                        finish(s);return;
                    }
                    try{
                        if(!show(s,next)){
                            finish(s);log.warning("[CookbookLab] next page rejected or session ended");
                        }
                    }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
                        finish(s);log.log(Level.WARNING,"[CookbookLab] next page failed",failure);
                    }
                },2L);
            }catch(RuntimeException failure){finish(s);log.log(Level.WARNING,"[CookbookLab] scheduling failed",failure);}
        },()->{
            if(handled.compareAndSet(false,true)&&active(s)){
                finish(s);log.info("[CookbookLab] closed or invalid; no navigation");
            }
        },failure->{finish(s);log.log(Level.WARNING,"[CookbookLab] callback failure",failure);});
        if(accepted)log.info("[CookbookLab] requested "+screen.title(s.framed())+" buttons="+labels.size());
        return accepted;
    }
}
