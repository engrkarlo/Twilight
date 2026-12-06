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
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;
import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;

/** Retexture supported inline and registered Java dialogs. Geyser retains dialog ownership and action permissions. */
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
    private final BookGate books=new BookGate();
    private final RegistryGate registryGate=new RegistryGate();
    /** Rewrite registry entries once, retaining IDs and original actions.
     * Native show_dialog navigation then uses the same retextured definitions. */
    private final class RegistryGate extends PacketTranslator<ClientboundRegistryDataPacket>
            implements com.siberanka.twilight.geyser.TranslatorChain.Link {
        private PacketTranslator<ClientboundRegistryDataPacket> downstream;
        @Override public void translate(GeyserSession session,ClientboundRegistryDataPacket packet){
            ClientboundRegistryDataPacket forwarded=packet;
            try{
                DialogCatalog catalog=catalogs.apply(session);
                if(catalog!=null&&"minecraft:dialog".equals(packet.getRegistry().asString())){
                    var entries=new ArrayList<org.geysermc.mcprotocollib.protocol.data.game.RegistryEntry>();
                    int converted=0;
                    for(var entry:packet.getEntries()){
                        Object data=entry.getData();
                        NbtMap replacement=null;
                        if(data instanceof NbtMap tag&&converted<512)try{replacement=convert(catalog,session,tag);}
                        catch(RuntimeException|LinkageError failure){diagnostic("registered dialog fallback: "+failure.getMessage());}
                        if(replacement==null)entries.add(entry);
                        else{entries.add(new org.geysermc.mcprotocollib.protocol.data.game.RegistryEntry(entry.getId(),replacement));converted++;}
                    }
                    if(converted>0){forwarded=packet.withEntries(entries);diagnostic("converted "+converted+" registered dialogs");}
                }
            }catch(RuntimeException|LinkageError failure){diagnostic("dialog registry fallback: "+failure.getMessage());}
            downstream.translate(session,forwarded);
        }
        @Override public boolean shouldExecuteInEventLoop(){return true;}
        @Override public Object next(){return downstream;}
    }
    private NbtMap convert(DialogCatalog catalog,GeyserSession session,NbtMap tag){
        JsonObject json=componentTree(tag,0,new int[]{0}).getAsJsonObject();
        var page=catalog.scene(session.locale(),k->MinecraftLocale.getLocaleString(k,session.locale())).layout(json);
        return page==null?null:DialogPacketEncoder.encode(tag,page);
    }
    private boolean dialogBook(GeyserSession session){
        DialogCatalog catalog=catalogs.apply(session);
        if(catalog==null)return false;
        var stack=session.getPlayerInventory().getItemInHand();
        var item=stack.getItemData(session);
        if(item!=null&&item.getDefinition()!=null&&catalog.dialogBook(item.getDefinition().getIdentifier()))return true;
        try{
            var type=(org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentType)
                org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes.class.getField("ITEM_MODEL").get(null);
            Object model=stack.getComponent(type);
            if(model!=null)return catalog.dialogBook(String.valueOf(model.getClass().getMethod("asString").invoke(model)));
        }catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){}
        return false;
    }
    private void closeVirtualBook(GeyserSession session){
        var holder=session.getInventoryHolder();
        if(holder!=null&&holder.inventory() instanceof org.geysermc.geyser.inventory.LecternContainer lectern
                &&lectern.isBookInPlayerInventory()){
            org.geysermc.geyser.util.InventoryUtils.closeInventory(session,holder,true);
            diagnostic("closed virtual book lectern before dialog");
        }
    }
    /** Only suppress the client-side book presentation, never the Java use packet
     * or the datapack's written-book statistic. Ordinary readable books pass through. */
    private final class BookGate extends PacketTranslator<org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket>
            implements com.siberanka.twilight.geyser.TranslatorChain.Link {
        private PacketTranslator<org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket> downstream;
        @Override public void translate(GeyserSession session,org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket packet){
            try{
                if(dialogBook(session)){
                    session.setCurrentBook(null);
                    closeVirtualBook(session);
                    diagnostic("suppressed virtual lectern for dialog-only book");
                    return;
                }
            }catch(RuntimeException|LinkageError failure){diagnostic("book gate fallback: "+failure.getClass().getSimpleName());}
            downstream.translate(session,packet);
        }
        @Override public boolean shouldExecuteInEventLoop(){return true;}
        @Override public Object next(){return downstream;}
    }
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
        var bookType=org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket.class;
        var bookTranslator=translators.get(bookType);
        if(bookTranslator!=null&&!com.siberanka.twilight.geyser.TranslatorChain.installed(bookTranslator,books)){
            books.downstream=(PacketTranslator<org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket>)bookTranslator;
            translators.put(bookType,books);
        }
        var registryTranslator=translators.get(ClientboundRegistryDataPacket.class);
        if(registryTranslator!=null&&!com.siberanka.twilight.geyser.TranslatorChain.installed(registryTranslator,registryGate)){
            registryGate.downstream=(PacketTranslator<ClientboundRegistryDataPacket>)registryTranslator;
            translators.put(ClientboundRegistryDataPacket.class,registryGate);
        }
        var current=translators.get(ClientboundShowDialogGamePacket.class);
        if(current==null||com.siberanka.twilight.geyser.TranslatorChain.installed(current,this))return;
        original=(PacketTranslator<ClientboundShowDialogGamePacket>)current;
        translators.put(ClientboundShowDialogGamePacket.class,this);
    }
    @Override public void translate(GeyserSession session,ClientboundShowDialogGamePacket packet){
        ClientboundShowDialogGamePacket forwarded=packet;
        try{
            DialogCatalog catalog=catalogs.apply(session);
            if(catalog!=null&&dialogBook(session))closeVirtualBook(session);
            if(catalog!=null&&!packet.getDialog().isId()){
                NbtMap encoded=convert(catalog,session,packet.getDialog().custom());
                if(encoded!=null){
                    forwarded=packet.withDialog(Holder.ofCustom(encoded));
                    diagnostic("encoded native graphical dialog");
                }else diagnostic("unsupported or ordinary dialog; native form");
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
        if(registryGate.downstream!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(ClientboundRegistryDataPacket.class,registryGate,registryGate.downstream);
        if(books.downstream!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(
                org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket.class,books,books.downstream);
    }
}
