/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostReloadEvent;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.Holder;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundShowDialogConfigurationPacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundShowDialogGamePacket;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundClearDialogPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerClosePacket;
import com.siberanka.twilight.geyser.GeyserEvents;
import com.siberanka.twilight.geyser.TranslatorChain;
import com.siberanka.twilight.network.DialogTrace;

/** Add presentation hints before the original Geyser translator creates its form and callbacks. */
public final class GeyserDialogBridge implements AutoCloseable {
    private final EventRegistrar registrar;
    private final Observer<ClientboundShowDialogGamePacket> show=new Observer<>(ClientboundShowDialogGamePacket.class);
    private final Observer<ClientboundClearDialogPacket> clear=new Observer<>(ClientboundClearDialogPacket.class);
    private final Observer<ClientboundOpenBookPacket> book=new Observer<>(ClientboundOpenBookPacket.class);
    private final Observer<ClientboundOpenScreenPacket> open=new Observer<>(ClientboundOpenScreenPacket.class);
    private final Observer<ClientboundContainerClosePacket> close=new Observer<>(ClientboundContainerClosePacket.class);
    private final Observer<ClientboundRegistryDataPacket> registry=new Observer<>(ClientboundRegistryDataPacket.class);
    private final Observer<ClientboundShowDialogConfigurationPacket> configuration =
            new Observer<>(ClientboundShowDialogConfigurationPacket.class);
    private final boolean normalLayout;
    private final java.util.function.Function<GeyserSession,java.util.Set<String>> sceneSource;
    private volatile java.util.function.Function<GeyserSession,DialogGlyphCatalog> glyphSource=session->null;
    public interface Pages {
        boolean show(GeyserSession session, org.cloudburstmc.nbt.NbtMap dialog);
        void clear(GeyserSession session);
        default void bindDefinitions(java.util.function.BiFunction<GeyserSession,
                Holder<org.cloudburstmc.nbt.NbtMap>,org.cloudburstmc.nbt.NbtMap> resolver) {}
    }
    private record RegistrySnapshot(long epoch,java.util.Map<Integer,org.cloudburstmc.nbt.NbtMap> definitions) {}
    private final java.util.Map<GeyserSession,RegistrySnapshot> registeredDialogs=
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private volatile Pages pages;
    private final java.util.Map<GeyserSession,String> dduiReports=java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private org.cloudburstmc.nbt.NbtMap definition(GeyserSession session,Holder<org.cloudburstmc.nbt.NbtMap> holder){
        if(!holder.isId())return holder.custom();
        var snapshot=registeredDialogs.get(session);
        // Geyser increments this epoch before clearing registries during reconfiguration.
        if(snapshot==null || snapshot.epoch()!=session.getReconfigCount())return null;
        return snapshot.definitions().get(holder.id());
    }
    public GeyserDialogBridge withPages(Pages pages) {
        pages.bindDefinitions(this::definition);
        this.pages=pages;
        clear.attach();
        return this;
    }
    private volatile boolean closed;
    private volatile ViewerTransactions viewerTransactions;
    private final java.util.Set<GeyserSession> viewerSessions=java.util.Collections.synchronizedSet(
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    private GeyserDialogBridge(Object owner, boolean normalLayout,
            java.util.function.Function<GeyserSession,java.util.Set<String>> sceneSource) {
        this.sceneSource=sceneSource;
        registrar = EventRegistrar.of(owner);
        this.normalLayout = normalLayout;
    }
    public static GeyserDialogBridge start(Object owner, boolean normalLayout){
        return start(owner,normalLayout,session->java.util.Set.of());
    }
    public static GeyserDialogBridge start(Object owner, boolean normalLayout,
            java.util.function.Function<GeyserSession,java.util.Set<String>> sceneSource){
        var bridge=new GeyserDialogBridge(owner, normalLayout,sceneSource);
        try{
            GeyserEvents.subscribe(bridge.registrar,GeyserPostInitializeEvent.class,e->bridge.attach());
            GeyserEvents.subscribe(bridge.registrar,GeyserPostReloadEvent.class,e->bridge.attach());
            GeyserEvents.subscribe(bridge.registrar,org.geysermc.geyser.api.event.bedrock.SessionJoinEvent.class,e->bridge.attachViewer());
            bridge.attach();
            return bridge;
        }catch(RuntimeException|LinkageError failure){bridge.close();throw failure;}
    }
    /** Stage 2: passive runtime layout verification; no changes to form responses. */
    public GeyserDialogBridge withGlyphSource(java.util.function.Function<GeyserSession,DialogGlyphCatalog> source){
        glyphSource=java.util.Objects.requireNonNull(source);return this;
    }
    private synchronized void attach(){
        if(closed)return;
        show.attach();
        registry.attach();
        configuration.attach();
        if(pages!=null)clear.attach();
        if (DialogTrace.enabled()) {
            clear.attach(); book.attach(); open.attach(); close.attach(); attachViewer();
        }
    }
    public void preview(GeyserSession session,ViewerPalette palette,
                        java.util.function.Consumer<PersistentDialogViewer.OpenResult> result){
        // Allow the command/chat screen and an immediately preceding container close
        // to settle, but never forcibly dismiss an actual inventory or live form.
        session.scheduleInEventLoop(()->previewAttempt(session,palette,result,0),250,java.util.concurrent.TimeUnit.MILLISECONDS);
    }
    private void previewAttempt(GeyserSession session,ViewerPalette palette,
                                java.util.function.Consumer<PersistentDialogViewer.OpenResult> result,int attempt){
        PersistentDialogViewer.OpenResult state;
        try{
            if(closed||!DialogTrace.enabled())state=PersistentDialogViewer.OpenResult.BRIDGE_CLOSED;
            else if(!attachViewer())state=PersistentDialogViewer.OpenResult.HOOK_MISSING;
            else state=PersistentDialogViewer.open(session,palette);
        }catch(RuntimeException|LinkageError failure){
            DialogTrace.log(session,"viewer error="+failure.getClass().getSimpleName());
            state=PersistentDialogViewer.OpenResult.FAILED;
        }
        if(state==PersistentDialogViewer.OpenResult.CLOSING&&attempt<8){
            session.scheduleInEventLoop(()->previewAttempt(session,palette,result,attempt+1),250,java.util.concurrent.TimeUnit.MILLISECONDS);
            return;
        }
        if(state==PersistentDialogViewer.OpenResult.OPENED)viewerSessions.add(session);
        var transactionHead=Registries.BEDROCK_PACKET_TRANSLATORS.get(
                org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket.class);
        DialogTrace.log(session,"viewer open result="+state+" holder="+holder(session)
                +" form="+session.hasFormOpen()+" closing="+session.isClosingInventory()
                +" pending="+session.getPendingOrCurrentBedrockInventoryId()
                +" hook="+(viewerTransactions!=null&&TranslatorChain.installed(transactionHead,viewerTransactions))
                +" transactionHead="+(transactionHead==null?"none":transactionHead.getClass().getName()));
        result.accept(state);
    }
    /** Recheck on join and on explicit preview, after other bridges may have registered.
     * Use a fresh immutable wrapper when the registry was replaced. Repointing
     * a previous wrapper can create a cycle if an opaque third-party wrapper
     * already holds a reference to it. */
    @SuppressWarnings("unchecked")
    private synchronized boolean attachViewer(){
        if(closed||!DialogTrace.enabled())return false;
        var registry=Registries.BEDROCK_PACKET_TRANSLATORS;
        var type=org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket.class;
        var current=registry.get(type);
        if(current==null)return false;
        if(viewerTransactions!=null&&TranslatorChain.installed(current,viewerTransactions))return true;
        var wrapper=new ViewerTransactions(
                (PacketTranslator<org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket>)current);
        registry.register(type,wrapper);
        viewerTransactions=wrapper;
        return TranslatorChain.installed(registry.get(type),wrapper);
    }
    private final class ViewerTransactions extends PacketTranslator<org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket> implements TranslatorChain.Link{
        private final PacketTranslator<org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket> downstream;
        ViewerTransactions(PacketTranslator<org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket> downstream){
            this.downstream=downstream;
        }
        void detach(){Registries.BEDROCK_PACKET_TRANSLATORS.get().replace(
                org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket.class,this,downstream);}
        @Override public void translate(GeyserSession session,org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket packet){
            if(PersistentDialogViewer.owns(session)){PersistentDialogViewer.resync(session);return;}
            downstream.translate(session,packet);
        }
        // The viewer and its fake slots are owned by the session event loop.
        @Override public boolean shouldExecuteInEventLoop(){return true;}
        @Override public Object next(){return downstream;}
    }
    private static String holder(GeyserSession session){
        var h=session.getInventoryHolder();
        return h==null?"none":h.inventory().getClass().getSimpleName();
    }
    private final class Observer<P extends Packet>{
        private final Class<P> type;
        private volatile Hook<P> installed;
        Observer(Class<P> type){this.type=type;}
        @SuppressWarnings("unchecked")
        synchronized void attach(){
            var translators=Registries.JAVA_PACKET_TRANSLATORS.get();
            var current=translators.get(type);
            if(current==null || (installed!=null && TranslatorChain.installed(current,installed)))return;
            var replacement=new Hook<>(this,(PacketTranslator<P>)current);
            installed=replacement;
            translators.put(type,replacement);
        }
        synchronized void detach(){
            var previous=installed;
            installed=null;
            if(previous!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(type,previous,previous.downstream);
        }
    }

    // Never reassign a wrapper's downstream after registration. An opaque
    // third-party wrapper may still reference an older Twilight hook.
    private final class Hook<P extends Packet> extends PacketTranslator<P> implements TranslatorChain.Link{
        private final Observer<P> owner;
        private final PacketTranslator<P> downstream;
        Hook(Observer<P> owner,PacketTranslator<P> downstream){this.owner=owner;this.downstream=downstream;}
        @Override public void translate(GeyserSession session,P packet){
            if(closed || owner.installed!=this){downstream.translate(session,packet);return;}
            P original = packet;
            try {
                if(!closed && PersistentDialogViewer.owns(session) && (packet instanceof ClientboundShowDialogGamePacket
                        ||packet instanceof ClientboundClearDialogPacket||packet instanceof ClientboundOpenBookPacket
                        ||packet instanceof ClientboundOpenScreenPacket))PersistentDialogViewer.close(session);
                if(packet instanceof ClientboundShowDialogGamePacket && DialogTrace.enabled())probeDdui(session);
                var live=pages;
                if (!closed && live!=null) {
                    if(packet instanceof ClientboundRegistryDataPacket registryPacket &&
                            RegistryPacketAccess.dialogCount(registryPacket)>=0){
                        registeredDialogs.remove(session);
                        registeredDialogs.put(session,new RegistrySnapshot(session.getReconfigCount(),
                                RegistryPacketAccess.definitions(registryPacket)));
                    }
                    if (packet instanceof ClientboundShowDialogGamePacket game) {
                        // A failing compatibility renderer must release its old view
                        // before the original Geyser route receives the new definition.
                        try {
                            var raw=definition(session,game.getDialog());
                            if(raw!=null && live.show(session,raw))return;
                            if(raw==null)DialogTrace.log(session,"live page declined: REGISTRY_DEFINITION_UNAVAILABLE");
                        } catch (RuntimeException | LinkageError failure) {
                            DialogTrace.log(session,"live page declined: RENDERER_EXCEPTION "+failure.getClass().getSimpleName());
                        }
                        live.clear(session);
                    } else if (packet instanceof ClientboundClearDialogPacket) live.clear(session);
                }
                if (!closed && normalLayout) packet = owner.type.cast(decorate(session,packet));
                if (!closed && DialogTrace.enabled()) {
                    String info = "java " + owner.type.getSimpleName() + " holder=" + holder(session);
                    if (original instanceof ClientboundShowDialogGamePacket showPacket)
                        info += showPacket.getDialog().isId() ? " registered id=" + showPacket.getDialog().id() : " inline";
                    if (original instanceof ClientboundRegistryDataPacket registryPacket) {
                        int count = RegistryPacketAccess.dialogCount(registryPacket);
                        if (count >= 0) DialogTrace.log(session, info + " entries=" + count + " marked=" + (packet != original));
                    } else {
                        DialogTrace.log(session, info + " marked=" + (packet != original));
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                DialogTrace.log(session, "native fallback: " + failure.getClass().getSimpleName());
            }
            downstream.translate(session,packet);
        }
        @Override public boolean shouldExecuteInEventLoop(){return downstream.shouldExecuteInEventLoop();}
        @Override public Object next(){return downstream;}
    }
    private void probeDdui(GeyserSession session){
        DduiCapabilities.Report report;
        try{report=DduiCapabilities.inspect(session.getUpstream().getSession().getPeer().getCodec());}
        catch(RuntimeException|LinkageError unavailable){report=DduiCapabilities.unavailable();}
        String summary=report.toString();
        if(!summary.equals(dduiReports.put(session,summary)))DialogTrace.log(session,"DDUI "+summary);
    }
    private Packet decorate(GeyserSession session,Packet packet) throws ReflectiveOperationException {
        // Registry definitions can be opened later in a different locale. Keep their native
        // semantics; the initial scene experiment is limited to actual inline show packets.
        if (packet instanceof ClientboundRegistryDataPacket registry) return RegistryPacketAccess.decorate(registry);
        var scenes=sceneSource.apply(session);
        java.util.function.Function<String,String> translation = key -> org.geysermc.geyser.text.MinecraftLocale.getLocaleString(
                key, session.locale()==null ? "en_us":session.locale());
        if (packet instanceof ClientboundShowDialogGamePacket show && !show.getDialog().isId()) {
            var original = show.getDialog().custom();
            if(DialogTrace.enabled()){
                // A layout failure cannot prevent the accepted form path from running.
                try{
                    var result=RuntimeDialogLayout.resolve(original,glyphSource.apply(session),translation);
                    if(result.status()!=RuntimeDialogLayout.Status.NOT_GRAPHICAL && result.status()!=RuntimeDialogLayout.Status.NO_CATALOG)
                        DialogTrace.log(session,"runtime glyph layout="+result.status()+(result.page()==null?"":
                                " bodies="+result.page().bodies().size()+" draws="+result.page().drawCount()));
                }catch(RuntimeException|LinkageError invalid){DialogTrace.log(session,"runtime glyph layout unavailable");}
            }
            var marked = GraphicalBody.decorate(original,scenes,translation);
            if(DialogTrace.enabled()&&!scenes.isEmpty()){
                Object title=marked.get("title");
                String hint=title instanceof String text?text:title instanceof org.cloudburstmc.nbt.NbtMap component?component.getString("text"):"";
                if(hint.startsWith(DialogLayout.PREFIX+"art_"))
                    DialogTrace.log(session,"bitmap scene matched; native actions="+marked.getList("actions",org.cloudburstmc.nbt.NbtType.COMPOUND).size());
                else if(marked==original)
                    DialogTrace.log(session,"bitmap scene unavailable or unsupported body; catalog="+scenes.size());
            }
            if (marked != original) return new ClientboundShowDialogGamePacket(Holder.ofCustom(marked));
        }
        if (packet instanceof ClientboundShowDialogConfigurationPacket show) {
            var marked = GraphicalBody.decorate(show.getDialog(),scenes,translation);
            if (marked != show.getDialog()) return new ClientboundShowDialogConfigurationPacket(marked);
        }
        return packet;
    }

    @Override public synchronized void close(){
        closed=true;
        registeredDialogs.clear();
        dduiReports.clear();
        GeyserEvents.unregisterAll(registrar);
        // Keep the guard installed until each owned fake inventory is closed on
        // its session event loop. Do not detach ahead of those queued closes.
        var guard=viewerTransactions;
        var sessions=new java.util.ArrayList<GeyserSession>();
        synchronized(viewerSessions){sessions.addAll(viewerSessions);viewerSessions.clear();}
        if(sessions.isEmpty()){if(guard!=null)guard.detach();}
        else{
            var remaining=new java.util.concurrent.atomic.AtomicInteger(sessions.size());
            for(var session:sessions){
                Runnable finished=()->{if(remaining.decrementAndGet()==0&&guard!=null)guard.detach();};
                if(session.isClosed()){finished.run();continue;}
                try{session.executeInEventLoop(()->{
                    try{PersistentDialogViewer.close(session);}finally{finished.run();}
                });}catch(RuntimeException failure){finished.run();}
            }
        }
        configuration.detach();show.detach();clear.detach();book.detach();open.detach();close.detach();registry.detach();
    }
}
