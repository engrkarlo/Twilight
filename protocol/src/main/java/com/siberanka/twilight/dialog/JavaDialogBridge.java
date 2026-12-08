/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.siberanka.twilight.geyser.GeyserEvents;
import com.siberanka.twilight.geyser.TranslatorChain;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import io.netty.channel.Channel;
import org.cloudburstmc.protocol.bedrock.netty.codec.packet.BedrockPacketCodec;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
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
    private final Consumer<BookUseRequest> confirmedBookOpen;
    private final List<Hook<?>> hooks = new ArrayList<>();
    private final List<BookInputHook> bookHooks = new ArrayList<>();
    private final Map<GeyserSession, BookUseRequest> bookUses = Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<Channel, DialogFormHandoff> handoffs = Collections.synchronizedMap(new WeakHashMap<>());
    private final java.util.Set<String> warned = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    private JavaDialogBridge(Object owner, Predicate<GeyserConnection> ready, Logger logger,
                             Consumer<BookUseRequest> confirmedBookOpen) {
        registrar = EventRegistrar.of(owner);
        this.ready = ready;
        this.logger = logger;
        this.confirmedBookOpen = confirmedBookOpen;
    }

    public static JavaDialogBridge start(Object owner, Predicate<GeyserConnection> ready, Logger logger) {
        return start(owner, ready, logger, ignored -> {});
    }

    public static JavaDialogBridge start(Object owner, Predicate<GeyserConnection> ready, Logger logger,
                                         Consumer<BookUseRequest> confirmedBookOpen) {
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
        var translators = Registries.BEDROCK_PACKET_TRANSLATORS.get();
        var current = translators.get(InventoryTransactionPacket.class);
        if (current == null) {
            warn("missing inventory transaction translator");
            return;
        }
        for (var hook : bookHooks) if (TranslatorChain.installed(current, hook)) return;
        @SuppressWarnings("unchecked") var hook = new BookInputHook((PacketTranslator<InventoryTransactionPacket>) current);
        translators.put(InventoryTransactionPacket.class, hook);
        bookHooks.add(hook);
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

    private void installHandoff(GeyserSession session) {
        try {
            Channel channel = session.getUpstream().getSession().getPeer().getChannel();
            if (!channel.isActive() || handoffs.containsKey(channel)) return;
            var handler = new DialogFormHandoff(logger);
            handoffs.put(channel, handler);
            channel.eventLoop().execute(() -> {
                try {
                    if (!closed && channel.isActive() && channel.pipeline().get(BedrockPacketCodec.NAME) != null
                            && channel.pipeline().get(DialogFormHandoff.NAME) == null) {
                        channel.pipeline().addAfter(BedrockPacketCodec.NAME, DialogFormHandoff.NAME, handler);
                        channel.closeFuture().addListener(f -> handoffs.remove(channel, handler));
                    } else handoffs.remove(channel, handler);
                } catch (RuntimeException failure) {
                    handoffs.remove(channel, handler);
                    warn("form handoff unavailable: " + failure.getClass().getSimpleName());
                }
            });
        } catch (RuntimeException | LinkageError failure) {
            warn("form handoff unavailable: " + failure.getClass().getSimpleName());
        }
    }

    private static boolean emptyWrittenBook(org.geysermc.geyser.inventory.GeyserItemStack stack) {
        var written = stack.getComponent(DataComponentTypes.WRITTEN_BOOK_CONTENT);
        return stack.is(Items.WRITTEN_BOOK)
                && stack.getComponent(DataComponentTypes.WRITABLE_BOOK_CONTENT) == null
                && (written == null || written.getPages().isEmpty());
    }

    private final class BookInputHook extends PacketTranslator<InventoryTransactionPacket> implements TranslatorChain.Link {
        private final PacketTranslator<InventoryTransactionPacket> next;
        BookInputHook(PacketTranslator<InventoryTransactionPacket> next) { this.next = next; }

        @Override public void translate(GeyserSession session, InventoryTransactionPacket packet) {
            if (!closed) try {
                if (ready.test(session) && packet.getTransactionType() == InventoryTransactionType.ITEM_USE) {
                    bookUses.remove(session);
                    int slot = packet.getHotbarSlot();
                    if (packet.getActionType() == 1 && slot >= 0 && slot <= 8 && packet.getItemInHand() != null) {
                        var inventory = session.getPlayerInventory();
                        var stack = inventory.getItem(inventory.getOffsetForHotbar(slot));
                        if (emptyWrittenBook(stack)
                                && stack.getItemData(session).getDefinition().equals(packet.getItemInHand().getDefinition())) {
                            bookUses.put(session, new BookUseRequest(session.javaUuid(), slot, System.nanoTime()));
                        }
                    }
                }
            } catch (RuntimeException | LinkageError failure) {
                warn("book input observation: " + failure.getClass().getSimpleName());
            }
            next.translate(session, packet);
        }

        @Override public boolean shouldExecuteInEventLoop() { return next.shouldExecuteInEventLoop(); }
        @Override public Object next() { return next; }
        void detach() { Registries.BEDROCK_PACKET_TRANSLATORS.get().replace(InventoryTransactionPacket.class, this, next); }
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
                        if (original instanceof ClientboundOpenBookPacket book && handleEmptyBook(session, book)) return;
                        packet = type.cast(decorate(session, original));
                        if (original instanceof ClientboundShowDialogGamePacket show) {
                            installHandoff(session);
                            releaseVirtualBook(session);
                            trace(session, "open play " + (show.getDialog().isId()
                                    ? "registry=" + show.getDialog().id()
                                    : "inline") + " pack=v2");
                        } else if (original instanceof ClientboundShowDialogConfigurationPacket) {
                            installHandoff(session);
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

        private boolean handleEmptyBook(GeyserSession session, ClientboundOpenBookPacket packet) {
            var inventory = session.getPlayerInventory();
            var stack = inventory.getItemInHand(packet.getHand());
            if (!emptyWrittenBook(stack)) return false;
            var request = bookUses.remove(session);
            if (packet.getHand() == Hand.MAIN_HAND && request != null
                    && request.slot() == inventory.getHeldItemSlot() && request.isRecent(System.nanoTime())) {
                confirmedBookOpen.accept(request);
                trace(session, "confirmed empty written-book use slot=" + request.slot());
            }
            // No pages can be displayed. Do not schedule a stale synthetic inventory.
            // Normal readable books and writable books still use the original translator.
            session.setCurrentBook(null);
            trace(session, "suppressed empty written-book inventory");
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
            for (var hook : bookHooks) hook.detach();
            bookHooks.clear();
            bookUses.clear();
            synchronized (handoffs) {
                handoffs.forEach((channel, handler) -> {
                    if (channel.isActive()) channel.eventLoop().execute(() -> {
                        if (channel.pipeline().context(handler) != null) channel.pipeline().remove(handler);
                    });
                });
                handoffs.clear();
            }
        }
    }
}
