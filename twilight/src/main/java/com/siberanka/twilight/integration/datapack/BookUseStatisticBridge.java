/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.integration.datapack;

import io.papermc.paper.datacomponent.DataComponentTypes;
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
    private final Map<UUID, BookUseAttempt> pending = new HashMap<>();
    private NativeAward nativeAward;
    private boolean unavailable;

    public BookUseStatisticBridge(Plugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.MONITOR)
    public void interact(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        var player = event.getPlayer();
        UUID id = player.getUniqueId();
        pending.remove(id);
        if (unavailable || (event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK)
                || event.useItemInHand() == Event.Result.DENY) return;
        var item = event.getItem();
        if (item == null || item.getType() != Material.WRITTEN_BOOK
                || item.hasData(DataComponentTypes.WRITTEN_BOOK_CONTENT)
                || item.hasData(DataComponentTypes.WRITABLE_BOOK_CONTENT)
                || !GeyserApi.api().isBedrockPlayer(id)) return;
        int before = player.getStatistic(Statistic.USE_ITEM, Material.WRITTEN_BOOK);
        var attempt = new BookUseAttempt(System.nanoTime(), before, false);
        pending.put(id, attempt);
        plugin.getLogger().info("Java dialog book statistic: accepted contentless interaction, native count=" + before);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void statistic(PlayerStatisticIncrementEvent event) {
        if (event.getStatistic() != Statistic.USE_ITEM || event.getMaterial() != Material.WRITTEN_BOOK) return;
        // A cancelled native increment also counts as an attempt: never bypass it.
        pending.computeIfPresent(event.getPlayer().getUniqueId(), (id, attempt) -> attempt.observedNativeAward());
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }

    /** Called from the Geyser event loop only after Java sends an open-book packet. */
    public void confirmedOpen(UUID id) {
        if (id == null || !plugin.isEnabled()) return;
        long confirmed = System.nanoTime();
        Bukkit.getScheduler().runTask(plugin, () -> finish(id, confirmed));
    }

    private void finish(UUID id, long confirmed) {
        var attempt = pending.get(id);
        if (attempt == null) {
            plugin.getLogger().info("Java dialog book statistic: no permitted contentless interaction to match");
            return;
        }
        // A delayed packet must not consume a newer interaction.
        if (!attempt.matches(confirmed)) return;
        pending.remove(id);
        var player = Bukkit.getPlayer(id);
        if (unavailable || player == null || !player.isOnline() || player.isDead()
                || !GeyserApi.api().isBedrockPlayer(id)) return;
        int current = player.getStatistic(Statistic.USE_ITEM, Material.WRITTEN_BOOK);
        if (!attempt.shouldRepair(confirmed, current)) {
            plugin.getLogger().info("Java dialog book statistic: native award observed or count changed; no repair");
            return;
        }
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
            pending.clear();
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
