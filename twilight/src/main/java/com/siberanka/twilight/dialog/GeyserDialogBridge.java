/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.google.gson.*;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostReloadEvent;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.dialog.*;
import org.geysermc.geyser.session.dialog.input.ParsedInputs;
import org.geysermc.geyser.text.MinecraftLocale;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundShowDialogGamePacket;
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
        Graphical replacement=null;
        try{
            DialogCatalog catalog=catalogs.apply(session);
            if(catalog!=null&&!packet.getDialog().isId()){
                NbtMap tag=packet.getDialog().custom();
                JsonObject json=new Gson().toJsonTree(tag).getAsJsonObject();
                var page=catalog.scene(session.locale(),k->MinecraftLocale.getLocaleString(k,session.locale())).layout(json);
                if(page!=null)replacement=new Graphical(session,tag,page);
            }
        }catch(RuntimeException|LinkageError failure){
            if(!warned){warned=true;logger.warning("Graphical dialog fallback: "+failure.getMessage());}
        }
        if(replacement==null){original.translate(session,packet);return;}
        session.getDialogManager().openDialog(replacement);
    }
    @Override public boolean shouldExecuteInEventLoop(){return true;}
    @Override public Object next(){return original;}
    @Override public synchronized void close(){
        com.siberanka.twilight.geyser.GeyserEvents.unregisterAll(registrar);
        if(original!=null)Registries.JAVA_PACKET_TRANSLATORS.get().replace(ClientboundShowDialogGamePacket.class,this,original);
    }
    private static final class Graphical extends Dialog {
        private final GeyserSession session;
        private final DialogScene.Page page;
        private final List<Optional<DialogButton>> buttons=new ArrayList<>();
        private final Optional<DialogButton> exit;
        Graphical(GeyserSession session,NbtMap raw,DialogScene.Page page){
            super(raw);this.session=session;this.page=page;
            List<NbtMap> original=new ArrayList<>(raw.getList("actions",NbtType.COMPOUND));
            if(original.isEmpty()&&raw.get("action") instanceof NbtMap a)original.add(a);
            exit=DialogButton.read(session.javaRegistries(),raw.get("exit_action"));
            if(raw.get("exit_action") instanceof NbtMap e)original.add(e);
            for(var cell:page.cells()){
                Optional<DialogButton> button=Optional.empty();
                if(cell.originalButton()>=0)button=DialogButton.read(session.javaRegistries(),original.get(cell.originalButton()));
                else if(cell.action()!=null){
                    JsonObject a=cell.action();var action=NbtMap.builder();
                    String type=a.get("type").getAsString();action.putString("type",type);
                    if(type.equals("run_command"))action.putString("command",a.get("command").getAsString());
                    else if(type.equals("open_url"))action.putString("url",a.get("url").getAsString());
                    else throw new IllegalArgumentException("unsupported click action");
                    button=DialogButton.read(session.javaRegistries(),NbtMap.builder().putString("label","").putCompound("action",action.build()).build());
                    if(button.isEmpty()||button.get().action().isEmpty())throw new IllegalArgumentException("unreadable dialog action");
                }
                buttons.add(button);
            }
        }
        @Override protected Optional<DialogButton> onCancel(){return exit;}
        @Override protected void addCustomComponents(DialogHolder holder,CustomForm.Builder builder){}
        @Override protected void addCustomComponents(DialogHolder holder,SimpleForm.Builder builder){}
        @Override public void sendForm(DialogHolder holder){
            if(session.getDialogManager().open()!=holder)return;
            SimpleForm.Builder b=SimpleForm.builder().title(DialogScene.TITLE).content("");
            for(var cell:page.cells()){
                if(cell.texture()!=null)b.button(cell.wire(),FormImage.of(FormImage.Type.PATH,cell.texture()));
                else b.button(cell.wire());
            }
            b.validResultHandler(response->{
                if(session.getDialogManager().open()!=holder)return;
                int id=response.clickedButtonId();
                if(id<0||id>=page.cells().size())return;
                var cell=page.cells().get(id);
                if(!cell.clickable()){sendForm(holder);return;}
                if(cell.originalButton()>=0||buttons.get(id).isPresent()){
                    holder.runButton(buttons.get(id),ParsedInputs.EMPTY);return;
                }
                // Touch equivalent of show_text: a native detail form with a guarded return.
                session.sendDialogForm(SimpleForm.builder().title("Details").content(cell.tooltip()).button("Back")
                        .validResultHandler(ignored->sendForm(holder)).closedOrInvalidResultHandler(()->sendForm(holder)).build());
            });
            b.closedOrInvalidResultHandler(()->holder.closeDialog(exit));
            session.sendDialogForm(b.build());
        }
        @Override public void restoreForm(DialogHolder holder,ParsedInputs ignored){sendForm(holder);}
    }
}
