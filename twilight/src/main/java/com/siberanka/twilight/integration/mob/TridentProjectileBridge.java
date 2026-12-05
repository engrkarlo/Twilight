/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.integration.mob;

import com.google.gson.*;
import com.siberanka.twilight.geyser.GeyserEvents;
import com.siberanka.twilight.geyser.TranslatorChain;
import org.bukkit.Bukkit;
import org.bukkit.entity.Trident;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.event.lifecycle.*;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundAddEntityPacket;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.zip.ZipFile;

/** Selects the actual projectile's carried item, never the shooter's mutable hand. */
public final class TridentProjectileBridge implements AutoCloseable {
    private static final String PROPERTY = "twilight:trident_variant";
    private static final String PATH = "twilight/trident-projectiles.json";
    private final Plugin plugin;
    private final Map<String, Integer> selectors;
    private final EventRegistrar registrar;
    private final Hook hook = new Hook();
    private final AtomicBoolean warned = new AtomicBoolean();
    private volatile GeyserIntEntityProperty property;
    private volatile boolean closed;

    private TridentProjectileBridge(Plugin plugin, Map<String, Integer> selectors) {
        this.plugin = plugin;
        this.selectors = Map.copyOf(selectors);
        this.registrar = EventRegistrar.of(plugin);
    }

    /** Missing pack or catalog is normal before the first conversion. */
    public static Map<String,Integer> readSelectors(Path pack) throws IOException {
        if (java.nio.file.Files.notExists(pack)) return Map.of();
        Map<String, Integer> selectors = new HashMap<>();
        try (ZipFile zip = new ZipFile(pack.toFile())) {
            var entry = zip.getEntry(PATH);
            if (entry == null) return Map.of();
            if (entry.getSize() > 64 * 1024) throw new IOException("Trident projectile catalog too large");
            try (var reader = new java.io.InputStreamReader(zip.getInputStream(entry), java.nio.charset.StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                if (root.get("format").getAsInt() != 1) throw new IOException("Unsupported trident projectile catalog format");
                for (var value : root.getAsJsonObject("selectors").entrySet()) {
                    int id = value.getValue().getAsInt();
                    if (id > 0 && id <= 256) selectors.put(value.getKey(), id);
                }
            }
        } catch (RuntimeException invalid) {
            throw new IOException("Invalid trident projectile catalog", invalid);
        }
        return Map.copyOf(selectors);
    }

    public Map<String,Integer> selectors() { return selectors; }

    public static TridentProjectileBridge start(Plugin plugin, Path pack) throws IOException {
        Map<String,Integer> selectors = readSelectors(pack);
        if (selectors.isEmpty()) return null;
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            plugin.getLogger().warning("Custom trident projectile selection is unavailable on Folia.");
            return null;
        } catch (ClassNotFoundException paper) { }
        var bridge = new TridentProjectileBridge(plugin, selectors);
        GeyserEvents.subscribe(bridge.registrar, GeyserDefineEntityPropertiesEvent.class, event ->
                bridge.property = event.registerIntegerProperty(Identifier.of("minecraft:thrown_trident"),
                        Identifier.of(PROPERTY), 0, 256, 0));
        GeyserEvents.subscribe(bridge.registrar, GeyserPostInitializeEvent.class, event -> bridge.attach());
        GeyserEvents.subscribe(bridge.registrar, GeyserPostReloadEvent.class, event -> bridge.attach());
        bridge.attach();
        plugin.getLogger().info("Loaded " + selectors.size() + " custom trident projectile selectors.");
        return bridge;
    }

    static int select(Map<String,Integer> selectors, String model, Integer cmd) {
        if (cmd != null && selectors.containsKey("cmd=" + cmd)) return selectors.get("cmd=" + cmd);
        return model == null ? 0 : selectors.getOrDefault("model=" + model, 0);
    }

    @SuppressWarnings("deprecation")
    private int select(ItemStack stack) {
        if (stack == null || stack.getType() != org.bukkit.Material.TRIDENT || !stack.hasItemMeta()) return 0;
        var meta = stack.getItemMeta();
        String model = meta.hasItemModel() && meta.getItemModel() != null ? meta.getItemModel().toString() : null;
        Integer cmd = meta.hasCustomModelData() ? meta.getCustomModelData() : null;
        return select(selectors, model, cmd);
    }

    private void spawned(GeyserSession session, ClientboundAddEntityPacket packet) {
        if (closed || property == null || !packet.getType().name().equals("TRIDENT")) return;
        var entity = session.getEntityCache().getEntityByJavaId(packet.getEntityId());
        if (entity == null || entity.uuid() == null) return;
        UUID uuid = entity.uuid();
        int javaId = packet.getEntityId();
        Bukkit.getScheduler().runTask(plugin, () -> resolve(session, javaId, uuid, true));
    }

    private void resolve(GeyserSession session, int javaId, UUID uuid, boolean retry) {
        if (closed) return;
        try {
            if (!(Bukkit.getEntity(uuid) instanceof Trident trident)) {
                if (retry) Bukkit.getScheduler().runTaskLater(plugin, () -> resolve(session, javaId, uuid, false), 2L);
                return;
            }
            int id = select(trident.getItemStack());
            if (id == 0) return;
            session.executeInEventLoop(() -> {
                if (closed || property == null) return;
                var current = session.getEntityCache().getEntityByJavaId(javaId);
                if (current == null || !current.isValid() || !uuid.equals(current.uuid())) return;
                try {
                    current.updateProperty(property, id);
                    current.updateBedrockMetadata();
                } catch (RuntimeException | LinkageError failure) { warn(failure); }
            });
        } catch (RuntimeException | LinkageError failure) { warn(failure); }
    }

    private void warn(Throwable failure) {
        if (warned.compareAndSet(false,true)) plugin.getLogger().log(Level.WARNING,
                "Custom trident projectile selection failed; vanilla projectile retained.", failure);
    }

    private synchronized void attach() {
        if (closed) return;
        var map = Registries.JAVA_PACKET_TRANSLATORS.get();
        var current = map.get(ClientboundAddEntityPacket.class);
        if (current == null || TranslatorChain.installed(current, hook)) return;
        hook.original = current;
        map.put(ClientboundAddEntityPacket.class, hook);
    }

    @Override public synchronized void close() {
        closed = true;
        GeyserEvents.unregisterAll(registrar);
        if (hook.original != null) Registries.JAVA_PACKET_TRANSLATORS.get()
                .replace(ClientboundAddEntityPacket.class, hook, hook.original);
    }

    private final class Hook extends PacketTranslator<ClientboundAddEntityPacket> implements TranslatorChain.Link {
        private volatile PacketTranslator<? extends Packet> original;
        @SuppressWarnings("unchecked")
        @Override public void translate(GeyserSession session, ClientboundAddEntityPacket packet) {
            ((PacketTranslator<ClientboundAddEntityPacket>)original).translate(session, packet);
            try { spawned(session, packet); } catch (RuntimeException | LinkageError failure) { warn(failure); }
        }
        @Override public boolean shouldExecuteInEventLoop() { return original.shouldExecuteInEventLoop(); }
        @Override public Object next() { return original; }
    }
}
