/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.integration.datapack;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.geysermc.geyser.api.GeyserApi;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** A block-targeted Bedrock tap may omit the Java use-in-air packet.
 * Restore a short real item-use window for explicitly long-use custom items.
 * The datapack's own using_item criterion, raycast and consumption remain authoritative.
 */
public final class DatapackUseBridge implements Listener {
    private final Plugin plugin;
    private final Set<UUID> pending=new HashSet<>();
    public DatapackUseBridge(Plugin plugin){this.plugin=plugin;}
    @EventHandler(priority=EventPriority.MONITOR)
    public void interact(PlayerInteractEvent event){
        if(event.getAction()!=Action.RIGHT_CLICK_BLOCK||event.getHand()!=EquipmentSlot.HAND
            ||event.useItemInHand()==Event.Result.DENY||event.useInteractedBlock()==Event.Result.DENY
            ||event.getClickedBlock()==null)return;
        var surface=event.getClickedBlock().getType();
        // Farmland and dirt are valid planting targets even if a particular
        // Paper version classifies a tool interaction on them as interactable.
        if(surface!=org.bukkit.Material.FARMLAND&&surface!=org.bukkit.Material.DIRT&&surface.isInteractable())return;
        var player=event.getPlayer();
        if(!GeyserApi.api().isBedrockPlayer(player.getUniqueId()))return;
        ItemStack item=event.getItem();
        if(item==null||item.getType().isAir()||!item.hasData(DataComponentTypes.ITEM_MODEL))return;
        var consumable=item.getData(DataComponentTypes.CONSUMABLE);
        if(consumable==null||consumable.consumeSeconds()<3600)return;
        // Let any genuine use-item packet arriving in the same tick win.
        UUID id=player.getUniqueId();
        if(!pending.add(id))return;
        ItemStack before=item.clone();
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(!player.isOnline()||player.isDead()||player.hasActiveItem()
                ||!before.equals(player.getInventory().getItemInMainHand())){
                pending.remove(id);return;
            }
            player.startUsingItem(EquipmentSlot.HAND);
            Bukkit.getScheduler().runTaskLater(plugin,()->{
                try{
                    if(player.isOnline()&&player.hasActiveItem()&&player.getActiveItemHand()==EquipmentSlot.HAND
                        &&before.isSimilar(player.getActiveItem()))player.clearActiveItem();
                }finally{pending.remove(id);}
            },3L);
        },1L);
    }
    @EventHandler public void quit(PlayerQuitEvent event){pending.remove(event.getPlayer().getUniqueId());}
}
