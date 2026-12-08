/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.integration.datapack;

import io.papermc.paper.datacomponent.DataComponentTypes;
import com.siberanka.twilight.dialog.BookUseRequest;
import org.bukkit.GameMode;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerStatisticIncrementEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.geysermc.geyser.api.GeyserApi;

/** Restore a missing native use award only for a confirmed contentless written-book interaction.
 * No datapack names, commands, or direct scoreboard writes. Paper owns all statistic criteria.
 */
public final class BookUseStatisticBridge implements Listener {
    private final Plugin plugin;
    // Main server thread only. The Geyser callback schedules work here.
    private final Map<UUID, Long> denied = new HashMap<>();
    private final Map<UUID, Long> nativeAttempts = new HashMap<>();
    private NativeAward nativeAward;
    private boolean unavailable;

    public BookUseStatisticBridge(Plugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.MONITOR)
    public void interact(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND
                || (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        if (event.getItem() == null || event.getItem().getType() != Material.WRITTEN_BOOK) return;
        if (event.useItemInHand() == Event.Result.DENY)
            denied.put(event.getPlayer().getUniqueId(), System.nanoTime());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void statistic(PlayerStatisticIncrementEvent event) {
        if (event.getStatistic() == Statistic.USE_ITEM && event.getMaterial() == Material.WRITTEN_BOOK)
            nativeAttempts.put(event.getPlayer().getUniqueId(), System.nanoTime());
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        denied.remove(event.getPlayer().getUniqueId());
        nativeAttempts.remove(event.getPlayer().getUniqueId());
    }

    /** The Java open-book response is matched to an actual Bedrock use transaction. */
    public void confirmedOpen(BookUseRequest request) {
        if (request.player() == null || !plugin.isEnabled()) return;
        Bukkit.getScheduler().runTask(plugin, () -> finish(request));
    }

    private void finish(BookUseRequest request) {
        UUID id = request.player();
        var player = Bukkit.getPlayer(id);
        if (unavailable || player == null || !player.isOnline() || player.isDead()
                || player.getGameMode() == GameMode.SPECTATOR || !GeyserApi.api().isBedrockPlayer(id)
                || player.getInventory().getHeldItemSlot() != request.slot()) return;
        var item = player.getInventory().getItemInMainHand();
        if (item.getType() != Material.WRITTEN_BOOK
                || item.hasData(DataComponentTypes.WRITTEN_BOOK_CONTENT)
                || item.hasData(DataComponentTypes.WRITABLE_BOOK_CONTENT)
                || player.hasCooldown(item.getType())) {
            plugin.getLogger().info("Java dialog book statistic: server slot is not a usable contentless book");
            return;
        }
        int current = player.getStatistic(Statistic.USE_ITEM, Material.WRITTEN_BOOK);
        if (!BookUseAttempt.shouldRepair(request, System.nanoTime(), denied.get(id), nativeAttempts.get(id), current)) {
            plugin.getLogger().info("Java dialog book statistic: denied, stale or native award observed; no repair");
            return;
        }
        // Record before calling the native method: duplicate confirmations cannot award again.
        nativeAttempts.put(id, System.nanoTime());
        try {
            if (nativeAward == null) nativeAward = NativeAward.resolve();
            // Bukkit incrementStatistic sets objectives to the lifetime total on some Paper versions.
            // The native awardStat path increments every matching objective by exactly one instead.
            Object handle = player.getClass().getMethod("getHandle").invoke(player);
            nativeAward.award().invoke(handle, nativeAward.stat(), 1);
            plugin.getLogger().info("Java dialog book statistic: restored native award, count "
                    + current + " -> " + player.getStatistic(Statistic.USE_ITEM, Material.WRITTEN_BOOK));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            unavailable = true;
            denied.clear();
            nativeAttempts.clear();
            plugin.getLogger().log(Level.WARNING, "Java dialog book statistic: native award unavailable on this Paper build; repair disabled", failure);
        }
    }

    private record NativeAward(Method award, Object stat) {
        static NativeAward resolve() throws ReflectiveOperationException {
            Class<?> stats = Class.forName("net.minecraft.stats.Stats");
            Object itemUsed = stats.getField("ITEM_USED").get(null);
            Object book = Class.forName("net.minecraft.world.item.Items").getField("WRITTEN_BOOK").get(null);
            Object stat = Class.forName("net.minecraft.stats.StatType").getMethod("get", Object.class).invoke(itemUsed, book);
            Method award = Class.forName("net.minecraft.server.level.ServerPlayer")
                    .getMethod("awardStat", Class.forName("net.minecraft.stats.Stat"), int.class);
            return new NativeAward(award, stat);
        }
    }
}
