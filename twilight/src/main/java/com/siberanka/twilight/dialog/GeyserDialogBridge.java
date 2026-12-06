/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostReloadEvent;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundShowDialogGamePacket;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundClearDialogPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerClosePacket;
import com.siberanka.twilight.geyser.GeyserEvents;
import com.siberanka.twilight.geyser.TranslatorChain;
import com.siberanka.twilight.network.DialogTrace;

/** Phase 0: opt-in observation only. Geyser receives the exact original packet once. */
public final class GeyserDialogBridge implements AutoCloseable {
    private final EventRegistrar registrar;
    private final Observer<ClientboundShowDialogGamePacket> show=new Observer<>(ClientboundShowDialogGamePacket.class);
    private final Observer<ClientboundClearDialogPacket> clear=new Observer<>(ClientboundClearDialogPacket.class);
    private final Observer<ClientboundOpenBookPacket> book=new Observer<>(ClientboundOpenBookPacket.class);
    private final Observer<ClientboundOpenScreenPacket> open=new Observer<>(ClientboundOpenScreenPacket.class);
    private final Observer<ClientboundContainerClosePacket> close=new Observer<>(ClientboundContainerClosePacket.class);
    private final Observer<ClientboundRegistryDataPacket> registry=new Observer<>(ClientboundRegistryDataPacket.class);
    private boolean closed;

    private GeyserDialogBridge(Object owner){registrar=EventRegistrar.of(owner);}
    public static GeyserDialogBridge start(Object owner){
        var bridge=new GeyserDialogBridge(owner);
        try{
            GeyserEvents.subscribe(bridge.registrar,GeyserPostInitializeEvent.class,e->bridge.attach());
            GeyserEvents.subscribe(bridge.registrar,GeyserPostReloadEvent.class,e->bridge.attach());
            bridge.attach();
            return bridge;
        }catch(RuntimeException|LinkageError failure){bridge.close();throw failure;}
    }
    private synchronized void attach(){
        if(closed)return;
        show.attach();clear.attach();book.attach();open.attach();close.attach();registry.attach();
    }
    private static String holder(GeyserSession session){
        var h=session.getInventoryHolder();
        return h==null?"none":h.inventory().getClass().getSimpleName();
    }
    private static final class Observer<P extends Packet> extends PacketTranslator<P> implements TranslatorChain.Link{
        private final Class<P> type;
        private PacketTranslator<P> downstream;
        Observer(Class<P> type){this.type=type;}
        @SuppressWarnings("unchecked")
        void attach(){
            var translators=Registries.JAVA_PACKET_TRANSLATORS.get();
            var current=translators.get(type);
            if(current==null||TranslatorChain.installed(current,this))return;
            downstream=(PacketTranslator<P>)current;
            translators.put(type,this);
        }
        void detach(){
            if(downstream!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(type,this,downstream);
        }
        @Override public void translate(GeyserSession session,P packet){
            // Even diagnostic failure cannot interfere with the actual translator.
            try{
                if(DialogTrace.enabled()){
                    if(packet instanceof ClientboundRegistryDataPacket){
                        int count=RegistryPacketAccess.dialogCount(packet);
                        if(count>=0)DialogTrace.log(session,"java dialog registry entries="+count+" unchanged");
                    }else{
                        String info="java "+type.getSimpleName()+" holder="+holder(session);
                        if(packet instanceof ClientboundShowDialogGamePacket dialog)
                            info+=dialog.getDialog().isId()?" registered id="+dialog.getDialog().id():" inline";
                        DialogTrace.log(session,info+" unchanged");
                    }
                }
            }catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){}
            downstream.translate(session,packet);
        }
        @Override public boolean shouldExecuteInEventLoop(){return downstream.shouldExecuteInEventLoop();}
        @Override public Object next(){return downstream;}
    }
    @Override public synchronized void close(){
        closed=true;
        GeyserEvents.unregisterAll(registrar);
        show.detach();clear.detach();book.detach();open.detach();close.detach();registry.detach();
    }
}
