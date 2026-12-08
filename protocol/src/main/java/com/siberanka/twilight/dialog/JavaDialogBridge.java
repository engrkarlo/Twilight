/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.siberanka.twilight.geyser.GeyserEvents;
import com.siberanka.twilight.geyser.TranslatorChain;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.logging.Logger;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostReloadEvent;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.Holder;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundShowDialogConfigurationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundShowDialogGamePacket;

/** Version-scoped translator adapter; never creates or handles a form response. */
public final class JavaDialogBridge implements AutoCloseable {
    private final EventRegistrar registrar;
    private final Predicate<GeyserConnection> ready;
    private final Logger logger;
    private final List<Hook<?>> hooks = new ArrayList<>();
    private final java.util.Set<String> warned = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    private JavaDialogBridge(Object owner, Predicate<GeyserConnection> ready, Logger logger) {
        registrar = EventRegistrar.of(owner);
        this.ready = ready;
        this.logger = logger;
    }

    public static JavaDialogBridge start(Object owner, Predicate<GeyserConnection> ready, Logger logger) {
        var bridge = new JavaDialogBridge(owner, ready, logger);
        try {
            GeyserEvents.subscribe(bridge.registrar, GeyserPostInitializeEvent.class, e -> bridge.attach());
            GeyserEvents.subscribe(bridge.registrar, GeyserPostReloadEvent.class, e -> bridge.attach());
            bridge.attach();
            return bridge;
        } catch (RuntimeException | LinkageError failure) {
            bridge.close();
            throw failure;
        }
    }

    private synchronized void attach() {
        if (closed) return;
        attach(ClientboundRegistryDataPacket.class);
        attach(ClientboundShowDialogGamePacket.class);
        attach(ClientboundShowDialogConfigurationPacket.class);
    }

    @SuppressWarnings("unchecked")
    private <P extends Packet> void attach(Class<P> type) {
        var translators = Registries.JAVA_PACKET_TRANSLATORS.get();
        var current = translators.get(type);
        if (current == null) {
            warn("missing translator " + type.getSimpleName());
            return;
        }
        for (var hook : hooks) if (TranslatorChain.installed(current, hook)) return;
        var hook = new Hook<>(type, (PacketTranslator<P>) current);
        translators.put(type, hook);
        hooks.add(hook);
    }

    private Packet decorate(GeyserSession session, Packet packet) throws ReflectiveOperationException {
        if (packet instanceof ClientboundRegistryDataPacket registry) return RegistryPacketAccess.decorate(registry);
        if (packet instanceof ClientboundShowDialogGamePacket show && !show.getDialog().isId()) {
            var original = show.getDialog().custom();
            var marked = DialogPresentation.decorate(original);
            return marked == original ? packet : new ClientboundShowDialogGamePacket(Holder.ofCustom(marked));
        }
        if (packet instanceof ClientboundShowDialogConfigurationPacket show) {
            var original = show.getDialog();
            var marked = DialogPresentation.decorate(original);
            return marked == original ? packet : new ClientboundShowDialogConfigurationPacket(marked);
        }
        return packet;
    }

    private void warn(String reason) {
        if (warned.add(reason)) logger.warning("Java dialog parity: " + reason + "; native Geyser behavior retained");
    }

    private final class Hook<P extends Packet> extends PacketTranslator<P> implements TranslatorChain.Link {
        private final Class<P> type;
        private final PacketTranslator<P> next;
        Hook(Class<P> type, PacketTranslator<P> next) { this.type = type; this.next = next; }

        @Override public void translate(GeyserSession session, P original) {
            P packet = original;
            if (!closed) {
                try {
                    if (ready.test(session)) packet = type.cast(decorate(session, original));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    warn("adapter " + type.getSimpleName() + ": " + failure.getClass().getSimpleName());
                }
            }
            next.translate(session, packet);
        }

        @Override public boolean shouldExecuteInEventLoop() { return next.shouldExecuteInEventLoop(); }
        @Override public Object next() { return next; }
        void detach() { Registries.JAVA_PACKET_TRANSLATORS.get().replace(type, this, next); }
    }

    @Override public synchronized void close() {
        closed = true;
        try { GeyserEvents.unregisterAll(registrar); }
        finally {
            for (int i = hooks.size() - 1; i >= 0; i--) hooks.get(i).detach();
            hooks.clear();
        }
    }
}
