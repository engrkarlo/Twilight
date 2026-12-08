/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.siberanka.twilight.geyser.GeyserEvents;
import com.siberanka.twilight.geyser.TranslatorChain;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Logger;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostReloadEvent;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.inventory.LecternContainer;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.util.InventoryUtils;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundClearDialogPacket;
import java.util.concurrent.TimeUnit;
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
    private final Consumer<UUID> confirmedBookOpen;
    private final List<Hook<?>> hooks = new ArrayList<>();
    private final java.util.Set<String> warned = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    private JavaDialogBridge(Object owner, Predicate<GeyserConnection> ready, Logger logger,
                             Consumer<UUID> confirmedBookOpen) {
        registrar = EventRegistrar.of(owner);
        this.ready = ready;
        this.logger = logger;
        this.confirmedBookOpen = confirmedBookOpen;
    }

    public static JavaDialogBridge start(Object owner, Predicate<GeyserConnection> ready, Logger logger) {
        return start(owner, ready, logger, ignored -> {});
    }

    public static JavaDialogBridge start(Object owner, Predicate<GeyserConnection> ready, Logger logger,
                                         Consumer<UUID> confirmedBookOpen) {
        var bridge = new JavaDialogBridge(owner, ready, logger, confirmedBookOpen);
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
        attach(ClientboundOpenBookPacket.class);
        attach(ClientboundClearDialogPacket.class);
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

    private void trace(GeyserSession session, String event) {
        logger.info("Java dialog parity [session=" + Integer.toHexString(System.identityHashCode(session)) + "]: " + event);
    }

    // Only a synthetic held-book inventory belongs to this handoff, never a real lectern.
    private void releaseVirtualBook(GeyserSession session) {
        var holder = session.getInventoryHolder();
        if (holder == null || !(holder.inventory() instanceof LecternContainer book)
                || !book.isBookInPlayerInventory()) return;
        if (holder.pending() && !book.isDisplayed() && book.getBlockEntityTag() == null) {
            // An unprepared inventory has no fake block to restore (holder position defaults to zero).
            session.setInventoryHolder(null);
            if (session.getPendingOrCurrentBedrockInventoryId() == holder.bedrockId())
                session.setPendingOrCurrentBedrockInventoryId(-1);
        } else {
            InventoryUtils.closeInventory(session, holder, true);
        }
        trace(session, "released virtual held-book inventory before dialog");
    }

    private boolean dialogActive(GeyserSession session) {
        return session.getDialogManager().open() != null && session.hasFormOpen();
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
                    if (ready.test(session)) {
                        if (original instanceof ClientboundOpenBookPacket && deferEmptyBook(session, original)) return;
                        packet = type.cast(decorate(session, original));
                        if (original instanceof ClientboundShowDialogGamePacket show) {
                            releaseVirtualBook(session);
                            trace(session, "open play " + (show.getDialog().isId()
                                    ? "registry=" + show.getDialog().id()
                                    : "inline") + " pack=v2");
                        } else if (original instanceof ClientboundShowDialogConfigurationPacket) {
                            trace(session, "open configuration pack=v2");
                        } else if (original instanceof ClientboundClearDialogPacket) {
                            trace(session, "clear from Java");
                        } else if (original instanceof ClientboundRegistryDataPacket registry) {
                            int count = RegistryPacketAccess.dialogCount(registry);
                            if (count >= 0) trace(session, "registry entries=" + count + " pack=v2");
                        }
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    warn("adapter " + type.getSimpleName() + ": " + failure.getClass().getSimpleName());
                }
            }
            next.translate(session, packet);
        }

        private boolean deferEmptyBook(GeyserSession session, P original) {
            var stack = session.getPlayerInventory().getItemInHand();
            var written = stack.getComponent(DataComponentTypes.WRITTEN_BOOK_CONTENT);
            if ((!stack.is(Items.WRITTEN_BOOK) && written == null)
                    || stack.getComponent(DataComponentTypes.WRITABLE_BOOK_CONTENT) != null
                    || (written != null && !written.getPages().isEmpty())) return false;
            if (stack.is(Items.WRITTEN_BOOK)) {
                confirmedBookOpen.accept(session.javaUuid());
                if (written == null) {
                    session.setCurrentBook(null);
                    trace(session, "suppressed contentless written-book open");
                    return true;
                }
            }
            // shortcut: a 200 ms arbitration window for empty written books; extend only with packet traces.
            // A normal readable or editable book is never deferred.
            if (dialogActive(session)) {
                session.setCurrentBook(null);
                trace(session, "ignored empty held-book open: dialog already active");
                return true;
            }
            var previous = session.getDialogManager().open();
            int slot = session.getPlayerInventory().getHeldItemSlot();
            int itemId = stack.getJavaId();
            int amount = stack.getAmount();
            var components = stack.getComponents();
            session.scheduleInEventLoop(() -> {
                var current = session.getPlayerInventory().getItemInHand();
                if (session.getPlayerInventory().getHeldItemSlot() != slot
                        || current.getJavaId() != itemId || current.getAmount() != amount
                        || !Objects.equals(current.getComponents(), components)) {
                    trace(session, "discarded stale empty-book open: held stack changed");
                    return;
                }
                if (!closed && ready.test(session) && (dialogActive(session)
                        || session.getDialogManager().open() != previous)) {
                    session.setCurrentBook(null);
                    trace(session, "ignored empty held-book open: dialog won handoff");
                    return;
                }
                next.translate(session, original);
            }, 200, TimeUnit.MILLISECONDS);
            trace(session, "deferred empty held-book open");
            return true;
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
