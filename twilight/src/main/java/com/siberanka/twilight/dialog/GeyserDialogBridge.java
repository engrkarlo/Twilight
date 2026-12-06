/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.google.gson.*;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostReloadEvent;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.text.MinecraftLocale;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundShowDialogGamePacket;
import org.geysermc.mcprotocollib.protocol.data.game.Holder;
import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;

/** Replace only supported inline graphical dialogs. Geyser retains dialog ownership and action permissions. */
public final class GeyserDialogBridge extends PacketTranslator<ClientboundShowDialogGamePacket>
        implements AutoCloseable,com.siberanka.twilight.geyser.TranslatorChain.Link {
    private final EventRegistrar registrar;
    private final Function<GeyserSession,DialogCatalog> catalogs;
    private final Logger logger;
    private boolean warned;
    private final Set<String> diagnostics=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private void diagnostic(String reason){
        if(diagnostics.size()<16&&diagnostics.add(reason))logger.info("Graphical dialog: "+reason);
    }
    private PacketTranslator<ClientboundShowDialogGamePacket> original;
    private GeyserDialogBridge(Object owner,Function<GeyserSession,DialogCatalog> catalogs,Logger logger){
        this.registrar=EventRegistrar.of(owner);this.catalogs=catalogs;this.logger=logger;
    }
    public static GeyserDialogBridge start(Object owner,Function<GeyserSession,DialogCatalog> catalogs,Logger logger){
        var bridge=new GeyserDialogBridge(owner,catalogs,logger);
        com.siberanka.twilight.geyser.GeyserEvents.subscribe(bridge.registrar,GeyserPostInitializeEvent.class,e->bridge.attach());
        com.siberanka.twilight.geyser.GeyserEvents.subscribe(bridge.registrar,GeyserPostReloadEvent.class,e->bridge.attach());
        bridge.attach();return bridge;
    }
    @SuppressWarnings("unchecked")
    private synchronized void attach(){
        var translators=Registries.JAVA_PACKET_TRANSLATORS.get();
        var current=translators.get(ClientboundShowDialogGamePacket.class);
        if(current==null||com.siberanka.twilight.geyser.TranslatorChain.installed(current,this))return;
        original=(PacketTranslator<ClientboundShowDialogGamePacket>)current;
        translators.put(ClientboundShowDialogGamePacket.class,this);
    }
    @Override public void translate(GeyserSession session,ClientboundShowDialogGamePacket packet){
        ClientboundShowDialogGamePacket forwarded=packet;
        try{
            DialogCatalog catalog=catalogs.apply(session);
            if(catalog!=null&&!packet.getDialog().isId()){
                NbtMap tag=packet.getDialog().custom();
                JsonObject json=componentTree(tag,0,new int[]{0}).getAsJsonObject();
                var page=catalog.scene(session.locale(),k->MinecraftLocale.getLocaleString(k,session.locale())).layout(json);
                if(page!=null){
                    forwarded=packet.withDialog(Holder.ofCustom(DialogPacketEncoder.encode(tag,page)));
                    diagnostic("encoded "+page.cells().size()+" cells with native action routing");
                }else diagnostic("unsupported or non-graphical body; native form");
            }else if(catalog==null)diagnostic("no matching graphical catalog for session; native form");
        }catch(RuntimeException|LinkageError failure){
            if(!warned){warned=true;logger.warning("Graphical dialog fallback: "+failure.getMessage());}
        }
        // Geyser's own translator is the sole owner of the dialog. This avoids
        // binary linkage to the changed Dialog constructor and registry APIs.
        if(forwarded==packet){original.translate(session,packet);return;}
        try{original.translate(session,forwarded);}
        catch(RuntimeException|LinkageError failure){
            if(!warned){warned=true;logger.warning("Graphical dialog action fallback: "+failure.getMessage());}
            original.translate(session,packet);
        }
    }
    // Avoid Gson's unconstrained recursive traversal on a server-provided NBT tree.
    private static JsonElement componentTree(Object value,int depth,int[] budget){
        if(depth>40||++budget[0]>20_000)throw new IllegalArgumentException("dialog NBT exceeds budget");
        if(value==null)return JsonNull.INSTANCE;
        if(value instanceof Map<?,?> map){
            JsonObject result=new JsonObject();
            for(var e:map.entrySet())result.add(String.valueOf(e.getKey()),componentTree(e.getValue(),depth+1,budget));
            return result;
        }
        if(value instanceof List<?> list){
            JsonArray result=new JsonArray();
            for(Object child:list)result.add(componentTree(child,depth+1,budget));
            return result;
        }
        if(value instanceof String text){
            if(text.length()>16384)throw new IllegalArgumentException("dialog string exceeds budget");
            return new JsonPrimitive(text);
        }
        if(value instanceof Number number)return new JsonPrimitive(number);
        if(value instanceof Boolean flag)return new JsonPrimitive(flag);
        throw new IllegalArgumentException("unsupported graphical dialog NBT");
    }
    @Override public boolean shouldExecuteInEventLoop(){return true;}
    @Override public Object next(){return original;}
    @Override public synchronized void close(){
        com.siberanka.twilight.geyser.GeyserEvents.unregisterAll(registrar);
        if(original!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(ClientboundShowDialogGamePacket.class,this,original);
    }
}
