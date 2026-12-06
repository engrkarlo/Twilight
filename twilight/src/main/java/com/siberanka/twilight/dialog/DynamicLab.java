/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.geyser.api.GeyserApi;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/** Isolated Phase 5 navigation; only the developer fixture uses this class. */
public final class DynamicLab {
    private static final ConcurrentHashMap<UUID,Session> ACTIVE=new ConcurrentHashMap<>();
    private record Session(JavaPlugin plugin,UUID uuid,Object connection,DynamicScreen.Mode mode){}
    private DynamicLab(){}
    public static void cancel(UUID uuid){ACTIVE.remove(uuid);}
    public static void cancelAll(){ACTIVE.clear();}
    private static boolean active(Session s){return ACTIVE.get(s.uuid())==s;}
    private static void finish(Session s){ACTIVE.computeIfPresent(s.uuid(),(k,current)->current==s?null:current);}

    public static String start(JavaPlugin plugin,UUID uuid,String test){
        var mode=switch(test){case "dynamicframe"->DynamicScreen.Mode.FRAMED;case "dynamicnative"->DynamicScreen.Mode.NATIVE;default->DynamicScreen.Mode.GRAPHICAL;};
        String variant=switch(test){case "dynamicalt"->"alt";case "dynamicempty"->"empty";default->"default";};
        var connection=GeyserApi.api().connectionByUuid(uuid);
        if(connection==null)return "This command requires a connected local Bedrock player.";
        var s=new Session(plugin,uuid,connection,mode);
        ACTIVE.put(uuid,s);
        try{
            if(!show(s,DynamicScreen.fixture(uuid,variant))){finish(s);return "Geyser rejected the dynamic request.";}
            // Bound abandoned lab sessions without scheduling a timeout per page.
            plugin.getServer().getScheduler().runTaskLater(plugin,()->finish(s),20L*600);
            return null;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            finish(s);
            throw new IllegalStateException("Dynamic lab could not open",failure);
        }
    }
    private static boolean show(Session s,DynamicScreen screen) throws ReflectiveOperationException{
        var api=GeyserApi.api();
        var connection=api.connectionByUuid(s.uuid());
        if(!active(s)||connection==null||connection!=s.connection())return false;
        var log=s.plugin().getLogger();
        var buttons=screen.buttons();
        var labels=buttons.stream().map(RuntimeFormAccess.Button::label).toList();
        var handled=new AtomicBoolean();
        boolean accepted=RuntimeFormAccess.sendButtons(GeyserApi.class,api,s.uuid(),screen.title(s.mode()),
                screen.content(),buttons,index->{
            if(!handled.compareAndSet(false,true)||!active(s)||GeyserApi.api().connectionByUuid(s.uuid())!=s.connection())return;
            if(index<0||index>=labels.size()){
                finish(s);log.warning("[DynamicLab] invalid index="+index);return;
            }
            log.info("[DynamicLab] "+screen.title(s.mode())+" response index="+index+" label="+labels.get(index));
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
                            finish(s);log.warning("[DynamicLab] next page rejected or session ended");
                        }
                    }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
                        finish(s);log.log(Level.WARNING,"[DynamicLab] next page failed",failure);
                    }
                },2L);
            }catch(RuntimeException failure){finish(s);log.log(Level.WARNING,"[DynamicLab] scheduling failed",failure);}
        },()->{
            if(handled.compareAndSet(false,true)&&active(s)){
                finish(s);log.info("[DynamicLab] closed or invalid; no navigation");
            }
        },failure->{finish(s);log.log(Level.WARNING,"[DynamicLab] callback failure",failure);});
        if(accepted)log.info("[DynamicLab] requested "+screen.title(s.mode())+" buttons="+labels.size());
        return accepted;
    }
}
