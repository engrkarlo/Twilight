/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.integration.dialog;

import com.siberanka.twilight.compiler.DialogPageLayout;
import com.siberanka.twilight.compiler.DialogPageUi;
import com.siberanka.twilight.dialog.GeyserDialogBridge;
import com.siberanka.twilight.dialog.GraphicalBody;
import com.siberanka.twilight.network.DialogTrace;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.dialog.*;
import org.geysermc.geyser.session.dialog.action.DialogAction;
import org.geysermc.geyser.session.dialog.input.ParsedInputs;
import org.geysermc.geyser.text.MinecraftLocale;
import org.geysermc.mcprotocollib.protocol.data.game.Holder;
import java.util.*;
import java.util.function.Function;

/** A real, read-only Paper container. Geyser keeps its container ID across server-driven page turns. */
public final class LiveDialogPages implements GeyserDialogBridge.Pages, Listener, AutoCloseable {
    private final JavaPlugin plugin;
    private final Function<GeyserSession,DialogPageLayout> packs;
    // Only the main server thread touches views or inventories.
    private final Map<UUID,View> views=new HashMap<>();
    private final java.util.concurrent.ConcurrentMap<UUID,DialogHolder> active=new java.util.concurrent.ConcurrentHashMap<>();
    private volatile boolean stopped;
    private record View(Inventory inventory, GeyserSession session, DialogHolder holder, List<DialogButton> actions, java.util.concurrent.atomic.AtomicLong lastTap) {}

    public LiveDialogPages(JavaPlugin plugin, Function<GeyserSession,DialogPageLayout> packs) {
        this.plugin=plugin;
        this.packs=packs;
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }

    private static boolean decline(GeyserSession session, String reason) {
        DialogTrace.log(session,"live page declined: "+reason);
        return false;
    }

    @Override public boolean show(GeyserSession session,NbtMap original) {
        if(stopped || session.javaUuid()==null)return decline(session,"SESSION_UNAVAILABLE");
        if(!Set.of("multi_action","minecraft:multi_action").contains(original.getString("type")))
            return decline(session,"UNSUPPORTED_DIALOG_TYPE");
        if(!"none".equals(original.getString("after_action")) || original.containsKey("exit_action")
                || !original.getBoolean("can_close_with_escape",true))
            return decline(session,"UNSUPPORTED_LIFECYCLE");
        if(!original.getList("inputs",NbtType.COMPOUND).isEmpty())return decline(session,"INPUT_TRANSPORT_REQUIRED");
        var catalog=packs.apply(session);
        if(catalog==null)return decline(session,"NO_PAGE_CATALOG");
        Object body=original.get("body");
        List<?> parts=body instanceof List<?> list?list:body instanceof NbtMap map?List.of(map):List.of();
        Function<String,String> language=k -> catalog.translate(k,MinecraftLocale.getLocaleString(k,
                session.locale()==null?"en_us":session.locale()));
        GraphicalBody.Artwork art=null;
        for(Object part:parts){
            if(!(part instanceof NbtMap map) || !Set.of("plain_message","minecraft:plain_message").contains(map.getString("type")))
                return decline(session,"UNSUPPORTED_BODY");
            if(GraphicalBody.explicitEmpty(map.get("contents")))continue;
            if(art!=null)return decline(session,"MULTIPLE_NONEMPTY_BODIES");
            art=GraphicalBody.resolveArtwork(map.get("contents"),language);
            if(art==null)return decline(session,"UNSUPPORTED_COMPONENT_OR_TRANSLATION");
        }
        if(art==null || art.runs().stream().allMatch(r->r.font().equals("minecraft:default")))
            return decline(session,"NOT_GRAPHICAL");
        var layout=catalog.layout(art.runs());
        if(layout==null){
            if(DialogTrace.enabled())DialogTrace.log(session,"live page declined: "+catalog.failureDetail(art.runs()));
            return false;
        }
        var buttons=new ArrayList<>(original.getList("actions",NbtType.COMPOUND));
        buttons.addAll(art.actions());
        if(buttons.isEmpty() || buttons.size()>DialogPageUi.SLOTS-DialogPageUi.ACTION_SLOT)
            return decline(session,"ACTION_CAPACITY");
        var definition=original.toBuilder().putList("actions",NbtType.COMPOUND,buttons).build();
        var actions=DialogButton.readList(session.javaRegistries(),buttons);
        for(int i=0;i<actions.size();i++){
            var action=actions.get(i).action().orElse(null);
            if(action==null && buttons.get(i).containsKey("action"))return decline(session,"ACTION_PARSE_FAILED");
            if(action!=null && !(action instanceof DialogAction.CommandAction || action instanceof DialogAction.Custom
                    || action instanceof DialogAction.DynamicCustom))return decline(session,"UNSUPPORTED_ACTION");
        }
        var encoded=DialogPageUi.encode(layout);
        String title=caption(original.get("title"),language);
        var captions=new ArrayList<String>();
        for(var button:buttons){
            String label=caption(button.get("label"),language);
            if(label==null)return decline(session,"UNRESOLVED_ACTION_LABEL");
            captions.add(label);
        }
        if(title==null)return decline(session,"UNRESOLVED_TITLE");
        var dialog=new MultiActionDialog(session.javaRegistries(),definition){
            @Override public void sendForm(DialogHolder holder){
                active.put(session.javaUuid(),holder);
                Bukkit.getScheduler().runTask(plugin,()->display(session,original,holder,title,encoded,captions,actions));
            }
            @Override public void restoreForm(DialogHolder holder,ParsedInputs inputs){
                // A command confirmation may have temporarily taken over the screen.
                // An active page with this holder needs no refresh.
                sendForm(holder);
            }
        };
        session.getDialogManager().openDialog(dialog);
        return true;
    }

    private void display(GeyserSession session,NbtMap original,DialogHolder holder,String title,List<String> encoded,
                         List<String> captions,List<DialogButton> actions){
        if(stopped||session.isClosed()||active.get(session.javaUuid())!=holder)return;
        UUID id=session.javaUuid();
        var player=Bukkit.getPlayer(id);
        if(player==null){active.remove(id,holder);return;}
        var previous=views.get(id);
        boolean reuse=previous!=null && previous.session()==session && player.getOpenInventory().getTopInventory()==previous.inventory();
        if(reuse && previous.holder()==holder)return;
        var inv=reuse?previous.inventory():Bukkit.createInventory(null,DialogPageUi.SLOTS,Component.text(DialogPageUi.TITLE));
        var items=new ItemStack[DialogPageUi.SLOTS];
        for(int i=0;i<encoded.size();i++)items[i]=paper(encoded.get(i));
        items[DialogPageUi.TITLE_SLOT]=paper("[tw:caption]"+title);
        for(int i=0;i<captions.size();i++)items[DialogPageUi.ACTION_SLOT+i]=paper("[tw:caption]"+captions.get(i));
        var view=new View(inv,session,holder,actions,new java.util.concurrent.atomic.AtomicLong());
        views.put(id,view);
        inv.setContents(items);
        if(!reuse){
            player.openInventory(inv);
            if(player.getOpenInventory().getTopInventory()!=inv){
                views.remove(id,view);
                active.remove(id,holder);
                session.executeInEventLoop(()->{
                    if(session.getDialogManager().open()==holder)session.getDialogManager().openDialog(Holder.ofCustom(original));
                });
                return;
            }
        }
        DialogTrace.log(session,reuse?"live page updated in the existing container":"live page container opened");
    }

    // Geyser-Spigot relocates Adventure, so no Geyser method signature crosses that boundary here.
    private static String caption(Object component,Function<String,String> language){
        var runs=GraphicalBody.resolve(component,language);
        if(runs.isEmpty())return component instanceof String text && text.isEmpty()?"":null;
        return runs.stream().map(GraphicalBody.Run::text).collect(java.util.stream.Collectors.joining());
    }

    private static ItemStack paper(String text){
        var item=new ItemStack(Material.PAPER);
        item.editMeta(m->m.displayName(Component.text(text).decoration(TextDecoration.ITALIC,false)));
        return item;
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent e){
        var v=views.get(e.getWhoClicked().getUniqueId());
        if(v==null || e.getView().getTopInventory()!=v.inventory())return;
        e.setCancelled(true);
        int index=e.getRawSlot()-DialogPageUi.ACTION_SLOT;
        if(index<0 || index>=v.actions().size() || e.getCurrentItem()==null
                || !(e.isLeftClick()||e.isRightClick()) || e.getClick()==ClickType.DOUBLE_CLICK)return;
        long now=System.nanoTime(),previous=v.lastTap().get();
        if(previous!=0 && now-previous<150_000_000L)return;
        v.lastTap().set(now);
        v.session().executeInEventLoop(()->{
            if(!isCurrent(v))return;
            var button=v.actions().get(index);
            if(button.action().orElse(null) instanceof DialogAction.CommandAction command){
                String root=command.trimmedCommand(v.session(),ParsedInputs.EMPTY).split(" ",2)[0];
                if(!v.session().getKnownCommands().contains(root)||v.session().getRestrictedCommands().contains(root)){
                    // Release our inventory before Geyser opens its native confirmation.
                    Bukkit.getScheduler().runTask(plugin,()->{
                        UUID id=v.session().javaUuid();
                        if(views.get(id)!=v || active.get(id)!=v.holder())return;
                        closeView(id,v);
                        v.session().executeInEventLoop(()->{
                            if(isCurrent(v))v.holder().runButton(Optional.of(button),ParsedInputs.EMPTY);
                        });
                    });
                    return;
                }
            }
            v.holder().runButton(Optional.of(button),ParsedInputs.EMPTY);
        });
    }
    // Called only on the Geyser event loop. The Paper view can be replaced
    // before queued clicks or confirmation callbacks are delivered.
    private boolean isCurrent(View view) {
        return !stopped && !view.session().isClosed()
                && active.get(view.session().javaUuid())==view.holder()
                && view.session().getDialogManager().open()==view.holder();
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void drag(InventoryDragEvent e){
        var v=views.get(e.getWhoClicked().getUniqueId());
        if(v!=null && e.getView().getTopInventory()==v.inventory())e.setCancelled(true);
    }
    @EventHandler public void closed(InventoryCloseEvent e){
        UUID id=e.getPlayer().getUniqueId();
        var v=views.get(id);
        if(v!=null && v.inventory()==e.getInventory()){
            views.remove(id,v);
            // A close for an old view must never remove or close its replacement.
            if(active.remove(id,v.holder()))
                v.session().executeInEventLoop(()->{
                    if(!stopped && !v.session().isClosed()
                            && v.session().getDialogManager().open()==v.holder())
                        v.holder().closeDialog(Optional.empty());
                });
        }
    }
    @EventHandler public void quit(PlayerQuitEvent event) {
        UUID id=event.getPlayer().getUniqueId();
        active.remove(id);
        views.remove(id);
    }

    @Override public void clear(GeyserSession session){
        if(stopped || session.javaUuid()==null)return;
        var previous=active.get(session.javaUuid());
        if(previous==null || previous.session()!=session || !active.remove(session.javaUuid(),previous))return;
        Bukkit.getScheduler().runTask(plugin,()->{
            // Do not let an already queued clear tear down a newer page.
            UUID id=session.javaUuid();
            if(active.get(id)!=null)return;
            var v=views.get(id);
            if(v!=null && v.session()==session)closeView(id,v);
        });
    }
    private void closeView(UUID id,View view){
        if(!views.remove(id,view))return;
        var player=Bukkit.getPlayer(id);
        if(player!=null && player.getOpenInventory().getTopInventory()==view.inventory())player.closeInventory();
    }
    @Override public void close(){
        stopped=true;
        active.clear();
        HandlerList.unregisterAll(this);
        Map.copyOf(views).forEach(this::closeView);
    }
}
