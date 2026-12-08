/* Copyright (c) 2026 siberanka. Twilight License (PolyForm Noncommercial 1.0.0 + terms), see LICENSE. */
package com.siberanka.twilight.integration.proxy;

import com.siberanka.twilight.protocol.PackChannel;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Offers this server's exported Bedrock pack to twilight-proxy over plugin messages.
 *
 * <p>Only active when a secret shared with the proxy exists: {@code proxy.secret} in Twilight's
 * configuration, Paper's Velocity forwarding secret or BungeeGuard's tokens. Requests must carry a
 * valid HMAC, a fresh timestamp and an unused nonce; one transfer runs at a time, at a bounded rate,
 * and stops when the player leaves; an active transfer uses a verified immutable copy. Without a secret nothing is announced and
 * every message on the channel is ignored.
 */
public final class ProxyPackChannel implements PluginMessageListener, Listener, AutoCloseable {
    private static final int CHUNKS_PER_TICK = 2;
    private static final long FULL_TRANSFER_COOLDOWN_MILLIS = 30_000;
    private static final int NONCE_MEMORY = 1024;

    private final Plugin plugin;
    /** Runs a task on the server (global region on Folia) after the given ticks. */
    private final java.util.function.ObjLongConsumer<Runnable> later;
    private final Path pack;
    private final List<PackChannel.Key> keys;
    private final Map<String, Boolean> usedNonces = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, false) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > NONCE_MEMORY;
        }
    });
    private final java.util.concurrent.ExecutorService io = java.util.concurrent.Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Twilight-ProxyPackIO");
        thread.setDaemon(true);
        return thread;
    });
    private volatile Fingerprint fingerprint;
    private Transfer active;
    private long lastCompleted;
    private volatile java.util.function.Consumer<PackChannel.Capabilities> capabilities = ignored -> { };
    private volatile java.util.function.Consumer<List<String>> displayed = ignored -> { };
    private volatile java.util.function.Consumer<PackChannel.Viewers> viewers = ignored -> { };
    private volatile java.util.function.Consumer<PackChannel.ModelReady> modelReady = ignored -> { };
    private volatile java.util.function.Consumer<UUID> viewerQuit = ignored -> { };
    private final java.util.concurrent.atomic.AtomicLong modelMessages = new java.util.concurrent.atomic.AtomicLong();

    private ProxyPackChannel(Plugin plugin, java.util.function.ObjLongConsumer<Runnable> later, Path pack,
                             List<PackChannel.Key> keys) {
        this.plugin = plugin;
        this.later = later;
        this.pack = pack;
        this.keys = List.copyOf(keys);
    }

    /** Receives the items the proxy saw in item displays without a model in this server's pack (verified). */
    public void onDisplayed(java.util.function.Consumer<List<String>> listener) {
        displayed = listener;
    }

    /** Receives the Bedrock players the proxy can show entity models to (verified). */
    public void onViewers(java.util.function.Consumer<PackChannel.Viewers> listener) {
        viewers = listener;
    }

    /** Receives the model ids the proxy's Geyser has definitions for (verified). */
    public void onModelReady(java.util.function.Consumer<PackChannel.ModelReady> listener) {
        modelReady = listener;
    }

    public void onViewerQuit(java.util.function.Consumer<UUID> listener) {
        viewerQuit = listener;
    }

    /**
     * Sends entity model state to the proxy through one of {@code via} (the Bedrock viewers) or, failing that, any online
     * player. False when nobody is online or the message is invalid.
     */
    public boolean sendModelState(byte[] body, java.util.Collection<UUID> via) {
        try {
            Player carrier = null;
            for (UUID id : via) {
                Player candidate = Bukkit.getPlayer(id);
                if (candidate != null && canSendModelState(candidate) && candidate.isOnline()) {
                    carrier = candidate;
                    break;
                }
            }
            if (carrier == null) {
                for (Player any : Bukkit.getOnlinePlayers()) {
                    if (canSendModelState(any)) {
                        carrier = any;
                        break;
                    }
                }
            }
            if (carrier == null) return false;
            carrier.sendPluginMessage(plugin, PackChannel.CHANNEL, PackChannel.modelState(keys.getFirst(), System.currentTimeMillis(), body));
            modelMessages.incrementAndGet();
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static boolean canSendModelState(Player player) {
        return !com.siberanka.twilight.integration.model.EntityModelRuntime.isFolia() || Folia.owns(player);
    }

    private static final class Folia {
        static boolean owns(Player player) {
            return Bukkit.isOwnedByCurrentRegion(player);
        }
    }

    /** Sends on the tracked player's backend connection, in order with their entity packets. */
    public boolean sendModelStateTo(UUID viewer, byte[] body) {
        Player player = Bukkit.getPlayer(viewer);
        if (player == null || !canSendModelState(player) || !player.isOnline()) return false;
        try {
            player.sendPluginMessage(plugin, PackChannel.CHANNEL, PackChannel.modelState(keys.getFirst(), System.currentTimeMillis(), body));
            modelMessages.incrementAndGet();
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    public long modelMessages() {
        return modelMessages.get();
    }

    /** Receives the proxy's verified statements of what its Bedrock runtime shows. */
    public void onCapabilities(java.util.function.Consumer<PackChannel.Capabilities> listener) {
        capabilities = listener;
    }

    /** Null (and a log line) when no secret is shared with a proxy. */
    public static ProxyPackChannel start(Plugin plugin, java.util.function.ObjLongConsumer<Runnable> later, Path exportedPack,
                                         String configuredSecret) {
        List<PackChannel.Key> keys = new ArrayList<>();
        for (String secret : secrets(plugin, configuredSecret)) {
            try { keys.add(PackChannel.Key.derive(secret)); }
            catch (IllegalArgumentException tooShort) { plugin.getLogger().warning("Ignoring a proxy secret shorter than 16 characters."); }
        }
        if (keys.isEmpty()) {
            plugin.getLogger().info("twilight-proxy pack sharing is off: no proxy secret (proxy.secret, Velocity forwarding or BungeeGuard).");
            return null;
        }
        ProxyPackChannel channel = new ProxyPackChannel(plugin, later, exportedPack, keys);
        var messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, PackChannel.CHANNEL);
        messenger.registerIncomingPluginChannel(plugin, PackChannel.CHANNEL, channel);
        Bukkit.getPluginManager().registerEvents(channel, plugin);
        plugin.getLogger().info("twilight-proxy pack sharing is on (" + keys.size() + " shared secret(s)).");
        return channel;
    }

    /** Explicit secret first, then the secrets the proxy setup already shares with this server. */
    static List<String> secrets(Plugin plugin, String configured) {
        List<String> secrets = new ArrayList<>();
        if (configured != null && !configured.isBlank()) secrets.add(configured.strip());
        File root = Bukkit.getWorldContainer().getAbsoluteFile();
        File paperGlobal = new File(root, "config/paper-global.yml");
        if (paperGlobal.isFile()) {
            var yaml = YamlConfiguration.loadConfiguration(paperGlobal);
            if (yaml.getBoolean("proxies.velocity.enabled")) add(secrets, yaml.getString("proxies.velocity.secret"));
        }
        File legacyPaper = new File(root, "paper.yml");
        if (legacyPaper.isFile()) {
            var yaml = YamlConfiguration.loadConfiguration(legacyPaper);
            if (yaml.getBoolean("settings.velocity-support.enabled")) add(secrets, yaml.getString("settings.velocity-support.secret"));
        }
        File bungeeGuard = new File(plugin.getDataFolder().getParentFile(), "BungeeGuard/config.yml");
        if (bungeeGuard.isFile()) {
            for (String token : YamlConfiguration.loadConfiguration(bungeeGuard).getStringList("allowed-tokens")) add(secrets, token);
        }
        return secrets;
    }

    private static void add(List<String> secrets, String secret) {
        if (secret != null && !secret.isBlank() && !secrets.contains(secret.strip())) secrets.add(secret.strip());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // After the proxy has registered the channel for this connection.
        later.accept(() -> announce(player), 40L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID player = event.getPlayer().getUniqueId();
        synchronized (this) {
            if (active != null && active.player.equals(player)) finish(active, false);
        }
        viewerQuit.accept(player);
    }

    /** Announces the current pack to the proxy through any online player (after a new build). */
    public void announceToAnyPlayer() {
        later.accept(() -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                announce(player);
                return;
            }
        }, 1L);
    }

    private void announce(Player player) {
        if (!player.isOnline()) return;
        if (io.isShutdown()) return;
        io.execute(() -> {
            Fingerprint current = fingerprint();
            if (current == null || io.isShutdown()) return;
            later.accept(() -> {
                if (player.isOnline() && !io.isShutdown()) player.sendPluginMessage(plugin, PackChannel.CHANNEL,
                        PackChannel.announce(keys.getFirst(), System.currentTimeMillis(), current.sha256, current.size));
            }, 1L);
        });
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!PackChannel.CHANNEL.equals(channel) || message == null || message.length > PackChannel.MAX_MESSAGE) return;
        Object decoded = PackChannel.read(message, keys, System.currentTimeMillis());
        if (decoded instanceof PackChannel.Capabilities features) {
            capabilities.accept(features);
            return;
        }
        if (decoded instanceof PackChannel.Viewers seen) {
            viewers.accept(seen);
            return;
        }
        if (decoded instanceof PackChannel.ModelReady seen) {
            modelReady.accept(seen);
            return;
        }
        if (decoded instanceof PackChannel.Displayed seen) {
            displayed.accept(seen.keys());
            return;
        }
        if (!(decoded instanceof PackChannel.Request request)) return;
        if (usedNonces.put(HexFormat.of().formatHex(request.nonce()), Boolean.TRUE) != null) return;
        Fingerprint current = fingerprint;
        if (current == null || !MessageDigest.isEqual(current.sha256, request.sha256())) return;
        synchronized (this) {
            long now = System.currentTimeMillis();
            if (active != null || now - lastCompleted < FULL_TRANSFER_COOLDOWN_MILLIS) return;
            active = new Transfer(player.getUniqueId(), request.nonce(), current);
        }
        pump();
    }

    /** Sends the next chunks of the active transfer, then again next tick until done. */
    private void pump() {
        Transfer transfer;
        synchronized (this) { transfer = active; }
        if (transfer == null) return;
        Player player = Bukkit.getPlayer(transfer.player);
        if (player == null || !player.isOnline() || io.isShutdown()) {
            finish(transfer, false);
            return;
        }
        int total = (int) ((transfer.pack.size + PackChannel.CHUNK_BYTES - 1) / PackChannel.CHUNK_BYTES);
        int first = transfer.next;
        io.execute(() -> {
            List<byte[]> chunks = new ArrayList<>();
            try {
                PackTransferSnapshot snapshot;
                synchronized (this) {
                    if (active != transfer) return;
                    snapshot = transfer.snapshot;
                }
                if (snapshot == null) {
                    snapshot = PackTransferSnapshot.open(pack, transfer.pack.size, transfer.pack.sha256);
                    synchronized (this) {
                        if (active != transfer) {
                            snapshot.close();
                            return;
                        }
                        transfer.snapshot = snapshot;
                    }
                }
                for (int index = first; index < total && index < first + CHUNKS_PER_TICK; index++) {
                    long position = (long) index * PackChannel.CHUNK_BYTES;
                    byte[] buffer = snapshot.read(position, (int) Math.min(PackChannel.CHUNK_BYTES, transfer.pack.size - position));
                    chunks.add(PackChannel.chunk(keys.getFirst(), transfer.nonce, index, total, buffer, buffer.length));
                }
            } catch (IOException failure) {
                plugin.getLogger().log(Level.WARNING, "Could not read the exported pack for twilight-proxy", failure);
                finish(transfer, false);
                return;
            }
            if (io.isShutdown()) return;
            later.accept(() -> {
                synchronized (this) { if (active != transfer) return; }
                Player carrier = Bukkit.getPlayer(transfer.player);
                if (carrier == null || !carrier.isOnline()) {
                    finish(transfer, false);
                    return;
                }
                for (byte[] chunk : chunks) carrier.sendPluginMessage(plugin, PackChannel.CHANNEL, chunk);
                transfer.next = first + chunks.size();
                if (transfer.next >= total) finish(transfer, true);
                else pump();
            }, 1L);
        });
    }

    private synchronized void finish(Transfer transfer, boolean complete) {
        if (active != transfer) return;
        active = null;
        if (transfer.snapshot != null) {
            try { transfer.snapshot.close(); }
            catch (IOException failure) { plugin.getLogger().log(Level.WARNING, "Could not close proxy transfer snapshot", failure); }
        }
        if (complete) lastCompleted = System.currentTimeMillis();
    }

    /** SHA-256 and size of the exported pack, recomputed only when the file changes. */
    private Fingerprint fingerprint() {
        try {
            if (!Files.isRegularFile(pack)) return null;
            var attributes = Files.readAttributes(pack, java.nio.file.attribute.BasicFileAttributes.class);
            long size = attributes.size();
            var modified = attributes.lastModifiedTime();
            Object fileKey = attributes.fileKey();
            Fingerprint cached = fingerprint;
            if (cached != null && cached.size == size && cached.modified.equals(modified)
                    && fileKey != null && fileKey.equals(cached.fileKey)) return cached;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(pack)) {
                byte[] buffer = new byte[65_536];
                for (int read; (read = input.read(buffer)) >= 0;) digest.update(buffer, 0, read);
            }
            var after = Files.readAttributes(pack, java.nio.file.attribute.BasicFileAttributes.class);
            if (after.size() != size || !modified.equals(after.lastModifiedTime())
                    || !java.util.Objects.equals(fileKey, after.fileKey())) return null;
            Fingerprint next = new Fingerprint(digest.digest(), size, modified, fileKey);
            fingerprint = next;
            return next;
        } catch (IOException | NoSuchAlgorithmException failure) {
            return null;
        }
    }

    @Override public void close() {
        var messenger = Bukkit.getMessenger();
        messenger.unregisterIncomingPluginChannel(plugin, PackChannel.CHANNEL, this);
        messenger.unregisterOutgoingPluginChannel(plugin, PackChannel.CHANNEL);
        HandlerList.unregisterAll(this);
        synchronized (this) { if (active != null) finish(active, false); }
        io.shutdownNow();
    }

    private record Fingerprint(byte[] sha256, long size, java.nio.file.attribute.FileTime modified, Object fileKey) {}

    private static final class Transfer {
        final UUID player;
        final byte[] nonce;
        final Fingerprint pack;
        int next;
        PackTransferSnapshot snapshot;

        Transfer(UUID player, byte[] nonce, Fingerprint pack) {
            this.player = player;
            this.nonce = nonce;
            this.pack = pack;
        }
    }
}
