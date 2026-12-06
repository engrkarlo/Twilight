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
    private static void trace(GeyserSession session,String event){
        com.siberanka.twilight.network.DialogTrace.log(session,event);
    }
    private static String holder(GeyserSession session){
        try{var h=session.getInventoryHolder();return h==null?"none":h.inventory().getClass().getSimpleName();}
        catch(RuntimeException|LinkageError failure){return "unavailable";}
    }
    private PacketTranslator<ClientboundShowDialogGamePacket> original;
    private final ContainerTrace<org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket> openTrace=new ContainerTrace<>();
    private final ContainerTrace<org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerClosePacket> closeTrace=new ContainerTrace<>();
    private static final class ContainerTrace<P extends org.geysermc.mcprotocollib.network.packet.Packet> extends PacketTranslator<P>
        implements com.siberanka.twilight.geyser.TranslatorChain.Link {
        private PacketTranslator<P> downstream;
        @Override public void translate(GeyserSession session,P packet){
            trace(session,"java "+packet.getClass().getSimpleName()+" before holder="+holder(session));
            downstream.translate(session,packet);
            trace(session,"java "+packet.getClass().getSimpleName()+" after holder="+holder(session));
        }
        @Override public boolean shouldExecuteInEventLoop(){return downstream.shouldExecuteInEventLoop();}
        @Override public Object next(){return downstream;}
    }
    @SuppressWarnings("unchecked")
    private <P extends org.geysermc.mcprotocollib.network.packet.Packet> void attachTrace(Class<P> type,ContainerTrace<P> observer){
        var translators=Registries.JAVA_PACKET_TRANSLATORS.get();
        var current=translators.get(type);
        if(current!=null&&!com.siberanka.twilight.geyser.TranslatorChain.installed(current,observer)){
            observer.downstream=(PacketTranslator<P>)current;
            translators.put(type,observer);
        }
    }
    private final BookGate books=new BookGate();
    private final RegistryGate registryGate=new RegistryGate();
    private final ClearGate clearGate=new ClearGate();
    private final Map<GeyserSession,Object> pending=Collections.synchronizedMap(new WeakHashMap<>());
    private volatile boolean closed;
    private final class ClearGate extends PacketTranslator<org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundClearDialogPacket>
        implements com.siberanka.twilight.geyser.TranslatorChain.Link {
        private PacketTranslator<org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundClearDialogPacket> downstream;
        @Override public void translate(GeyserSession session,org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundClearDialogPacket packet){
            trace(session,"java ClientboundClearDialogPacket pending="+pending.containsKey(session));
            pending.remove(session);
            downstream.translate(session,packet);
        }
        @Override public boolean shouldExecuteInEventLoop(){return true;}
        @Override public Object next(){return downstream;}
    }
    /** Rewrite registry entries once, retaining IDs and original actions.
     * Native show_dialog navigation then uses the same retextured definitions. */
    private final class RegistryGate extends PacketTranslator<ClientboundRegistryDataPacket>
            implements com.siberanka.twilight.geyser.TranslatorChain.Link {
        private PacketTranslator<ClientboundRegistryDataPacket> downstream;
        @Override public void translate(GeyserSession session,ClientboundRegistryDataPacket packet){
            ClientboundRegistryDataPacket forwarded=packet;
            try{
                DialogCatalog catalog=catalogs.apply(session);
                if(catalog!=null){
                    int[] count={0};
                    forwarded=(ClientboundRegistryDataPacket)RegistryPacketAccess.rewrite(packet,data->{
                        if(!(data instanceof NbtMap tag))return data;
                        try{
                            NbtMap replacement=convert(catalog,session,tag);
                            if(replacement!=null){count[0]++;return replacement;}
                        }catch(RuntimeException|LinkageError failure){diagnostic("registered dialog fallback: "+failure);}
                        return data;
                    });
                    if(count[0]>0)diagnostic("converted "+count[0]+" registered dialogs");
                }
            }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){diagnostic("dialog registry fallback: "+failure);}
            downstream.translate(session,forwarded);
        }
        @Override public boolean shouldExecuteInEventLoop(){return true;}
        @Override public Object next(){return downstream;}
    }
    private NbtMap convert(DialogCatalog catalog,GeyserSession session,NbtMap tag){
        JsonObject json=componentTree(tag,0,new int[]{0}).getAsJsonObject();
        var scene=catalog.scene(session.locale(),k->MinecraftLocale.getLocaleString(k,session.locale()));
        try{
            var page=scene.layout(json);
            trace(session,page==null?"layout native fallback reason="+scene.fallbackReason():
                "layout graphical cells="+page.cells().size()+" clickable="+page.cells().stream().filter(DialogScene.Cell::clickable).count());
            return page==null?null:DialogPacketEncoder.encode(tag,page);
        }catch(RuntimeException|LinkageError failure){
            trace(session,"layout/encode exception "+failure.getClass().getSimpleName()+" "+failure.getMessage());throw failure;
        }
    }
    private boolean dialogBook(GeyserSession session){
        return dialogBook(session,session.getPlayerInventory().getItemInHand())
            ||dialogBook(session,session.getPlayerInventory().getOffhand());
    }
    private boolean dialogBook(GeyserSession session,org.geysermc.geyser.inventory.GeyserItemStack stack){
        DialogCatalog catalog=catalogs.apply(session);
        if(catalog==null||stack==null||stack.isEmpty()){
            trace(session,"book match=false reason="+(catalog==null?"no catalog":"empty stack"));return false;
        }
        var item=stack.getItemData(session);
        String identifier=item!=null&&item.getDefinition()!=null?item.getDefinition().getIdentifier():"none";
        if(item!=null&&item.getDefinition()!=null&&catalog.dialogBook(identifier)){
            trace(session,"book match=true identifier="+identifier+" reason=catalog stripped written_book_content");return true;
        }
        trace(session,"book identifier="+identifier+" catalogMatch=false");
        try{
            var type=(org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentType)
                org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes.class.getField("ITEM_MODEL").get(null);
            Object model=stack.getComponent(type);
            if(model!=null){
                String key=RegistryPacketAccess.key(model);
                boolean matched=catalog.dialogBook(key);
                trace(session,"book model="+key+" match="+matched+" reason=catalog stripped written_book_content lookup");
                return matched;
            }
            trace(session,"book match=false reason=no item_model");
        }catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){
            trace(session,"book model lookup failed "+ignored.getClass().getSimpleName());
        }
        return false;
    }
    private boolean closeVirtualBook(GeyserSession session){
        var holder=session.getInventoryHolder();
        if(holder!=null&&holder.inventory() instanceof org.geysermc.geyser.inventory.LecternContainer lectern
                &&lectern.isBookInPlayerInventory()){
            org.geysermc.geyser.util.InventoryUtils.closeInventory(session,holder,true);
            diagnostic("closed virtual book lectern before dialog");
            trace(session,"closeVirtualBook=true holderAfter="+holder(session));
            return true;
        }
        trace(session,"closeVirtualBook=false holder="+holder(session));
        return false;
    }
    /** Only suppress the client-side book presentation, never the Java use packet
     * or the datapack's written-book statistic. Ordinary readable books pass through. */
    private final class BookGate extends PacketTranslator<org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket>
            implements com.siberanka.twilight.geyser.TranslatorChain.Link {
        private PacketTranslator<org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket> downstream;
        @Override public void translate(GeyserSession session,org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket packet){
            trace(session,"java ClientboundOpenBookPacket holder="+holder(session));
            try{
                var stack=session.getPlayerInventory().getItemInHand();
                Object hand=RegistryPacketAccess.invoke(packet,"getHand");
                if("OFF_HAND".equals(String.valueOf(hand)))stack=session.getPlayerInventory().getOffhand();
                if(dialogBook(session,stack)){
                    session.setCurrentBook(null);
                    closeVirtualBook(session);
                    diagnostic("suppressed virtual lectern for dialog-only book");
                    trace(session,"BookGate suppress hand="+hand);
                    return;
                }
            }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){diagnostic("book gate fallback: "+failure);trace(session,"BookGate exception "+failure);}
            trace(session,"BookGate forward");
            downstream.translate(session,packet);
            trace(session,"BookGate forwarded holder="+holder(session));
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
        if(com.siberanka.twilight.network.DialogTrace.enabled()){
            attachTrace(org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket.class,openTrace);
            attachTrace(org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerClosePacket.class,closeTrace);
        }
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
        var clearType=org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundClearDialogPacket.class;
        var clearTranslator=translators.get(clearType);
        if(clearTranslator!=null&&!com.siberanka.twilight.geyser.TranslatorChain.installed(clearTranslator,clearGate)){
            clearGate.downstream=(PacketTranslator<org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundClearDialogPacket>)clearTranslator;
            translators.put(clearType,clearGate);
        }
        var current=translators.get(ClientboundShowDialogGamePacket.class);
        if(current==null||com.siberanka.twilight.geyser.TranslatorChain.installed(current,this))return;
        original=(PacketTranslator<ClientboundShowDialogGamePacket>)current;
        translators.put(ClientboundShowDialogGamePacket.class,this);
    }
    @Override public void translate(GeyserSession session,ClientboundShowDialogGamePacket packet){
        ClientboundShowDialogGamePacket forwarded=packet;
        boolean transition=pending.remove(session)!=null;
        trace(session,"java ClientboundShowDialogGamePacket replacedPending="+transition+" holder="+holder(session));
        try{
            DialogCatalog catalog=catalogs.apply(session);
            // Only virtual book inventories are touched, never a placed lectern.
            if(catalog!=null&&dialogBook(session)){
                transition|=closeVirtualBook(session);
                session.setCurrentBook(null);
                transition=true;
            }
            if(catalog!=null&&!packet.getDialog().isId()){
                NbtMap encoded=convert(catalog,session,packet.getDialog().custom());
                if(encoded!=null){
                    forwarded=packet.withDialog(Holder.ofCustom(encoded));
                    diagnostic("encoded native graphical dialog");
                }else diagnostic("unsupported or ordinary dialog; native form");
            }else if(catalog==null){diagnostic("no matching graphical catalog for session; native form");trace(session,"native fallback: no matching pack catalog");}
            else {diagnostic("opening registered dialog ID "+packet.getDialog().id());trace(session,"registered dialog id="+packet.getDialog().id());}
        }catch(RuntimeException|LinkageError failure){
            trace(session,"show fallback "+failure);
            if(!warned){warned=true;logger.warning("Graphical dialog fallback: "+failure.getMessage());}
        }
        if(transition&&clearGate.downstream!=null){
            Object token=new Object();pending.put(session,token);
            ClientboundShowDialogGamePacket selected=forwarded;
            session.scheduleInEventLoop(()->{
                if(closed||pending.get(session)!=token){trace(session,"deferred DROP reason="+(closed?"bridge closed":"replaced or cleared"));return;}
                pending.remove(session);
                if(session.getInventoryHolder()!=null){trace(session,"deferred DROP reason=holder present type="+holder(session));return;}
                trace(session,"deferred SEND holder="+holder(session));
                forward(session,packet,selected);
            },250,java.util.concurrent.TimeUnit.MILLISECONDS);
            diagnostic("deferred dialog until virtual book closes");
            trace(session,"defer scheduled delayMs=250 holder="+holder(session));
            return;
        }
        forward(session,packet,forwarded);
    }
    private void forward(GeyserSession session,ClientboundShowDialogGamePacket packet,ClientboundShowDialogGamePacket forwarded){
        // Geyser's own translator is the sole owner of the dialog. This avoids
        // binary linkage to the changed Dialog constructor and registry APIs.
        trace(session,"forward dialog rewritten="+(forwarded!=packet)+" holder="+holder(session));
        if(forwarded==packet){original.translate(session,packet);return;}
        try{original.translate(session,forwarded);}
        catch(RuntimeException|LinkageError failure){
            trace(session,"forward rewritten failed; original fallback "+failure);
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
        closed=true;pending.clear();
        if(openTrace.downstream!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(
            org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket.class,openTrace,openTrace.downstream);
        if(closeTrace.downstream!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(
            org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerClosePacket.class,closeTrace,closeTrace.downstream);
        com.siberanka.twilight.geyser.GeyserEvents.unregisterAll(registrar);
        if(clearGate.downstream!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(
            org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundClearDialogPacket.class,clearGate,clearGate.downstream);
        if(original!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(ClientboundShowDialogGamePacket.class,this,original);
        if(registryGate.downstream!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(ClientboundRegistryDataPacket.class,registryGate,registryGate.downstream);
        if(books.downstream!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(
                org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket.class,books,books.downstream);
    }
}
