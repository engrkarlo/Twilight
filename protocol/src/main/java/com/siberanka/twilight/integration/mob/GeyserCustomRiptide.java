/* Copyright (c) 2026 siberanka. Twilight License (PolyForm Noncommercial 1.0.0 + terms), see LICENSE. */
package com.siberanka.twilight.integration.mob;

import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityMotionPacket;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostReloadEvent;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundSetEntityDataPacket;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Launches a Bedrock player who uses a trident enchanted with Riptide, when the Bedrock client does not.
 *
 * <p>A Bedrock client launches itself for Riptide only with the real {@code minecraft:trident}, and it announces
 * the spin attack to Geyser before the Java server answers. A custom trident is a Geyser custom item to the client,
 * which does not know it as a trident: the Java server's spin attack flag only made the player spin in place. A
 * vanilla trident can fail the same way (Geyser issue 6939; seen in water). So when the Java server starts the spin
 * attack of the session's own player and the client did not start it first, the bridge sends the launch Java computes
 * ({@link RiptideLaunch}) as a motion packet. When the client already started the spin attack, it launched itself
 * and nothing is sent, so a healthy vanilla trident is never pushed twice. Other players, tridents without Riptide
 * and every packet Geyser translates are untouched. It lives in the shared core, so it serves a Geyser on a backend
 * and a Geyser on a proxy.
 */
public final class GeyserCustomRiptide implements AutoCloseable {
    private static final String VANILLA_TRIDENT = "minecraft:trident";
    /** Riptide's id in a Bedrock item's {@code ench} list; fixed by Bedrock, whatever the Geyser build. */
    private static final int BEDROCK_RIPTIDE = 30;

    private final Logger logger;
    private final EventRegistrar registrar;
    private final Hook hook = new Hook();
    private final AtomicInteger decisions = new AtomicInteger();
    private final AtomicBoolean failureLogged = new AtomicBoolean();

    private GeyserCustomRiptide(Object owner, Logger logger) {
        this.logger = logger;
        this.registrar = EventRegistrar.of(owner);
    }

    public static GeyserCustomRiptide create(Object owner, Logger logger) {
        GeyserCustomRiptide bridge = new GeyserCustomRiptide(owner, logger);
        com.siberanka.twilight.geyser.GeyserEvents.subscribe(bridge.registrar, GeyserPostInitializeEvent.class, event -> bridge.attach());
        com.siberanka.twilight.geyser.GeyserEvents.subscribe(bridge.registrar, GeyserPostReloadEvent.class, event -> bridge.attach());
        if (Registries.JAVA_PACKET_TRANSLATORS.get().get(ClientboundSetEntityDataPacket.class) != null) bridge.attach();
        return bridge;
    }

    private synchronized void attach() {
        var translators = Registries.JAVA_PACKET_TRANSLATORS.get();
        PacketTranslator<? extends Packet> current = translators.get(ClientboundSetEntityDataPacket.class);
        if (current == null || com.siberanka.twilight.geyser.TranslatorChain.installed(current, hook)) return;
        hook.original = current;
        translators.put(ClientboundSetEntityDataPacket.class, hook);
    }

    @Override public synchronized void close() {
        GeyserApi.api().eventBus().unregisterAll(registrar);
        if (hook.original != null) {
            Registries.JAVA_PACKET_TRANSLATORS.get().replace(ClientboundSetEntityDataPacket.class, hook, hook.original);
        }
    }

    /**
     * Runs after Geyser applied the entity data. {@code clientStarted} is the spin attack flag before this packet:
     * the Bedrock client sets it itself when it launches, so only a spin attack that starts with this packet is one
     * the client did not start.
     */
    private void after(GeyserSession session, SessionPlayerEntity self, boolean clientStarted) {
        if (clientStarted || !self.getFlag(EntityFlag.DAMAGE_NEARBY_MOBS)) return;
        launch(session, self);
    }

    private void launch(GeyserSession session, SessionPlayerEntity self) {
        PlayerInventory inventory = session.getPlayerInventory();
        for (GeyserItemStack stack : new GeyserItemStack[]{inventory.getItemInHand(), inventory.getOffhand()}) {
            if (stack == null || stack.isEmpty() || !stack.is(Items.TRIDENT)) continue;
            // The item as Geyser sends it to the client: its enchantments and its identifier are what Bedrock sees,
            // and reading them here does not depend on how a Geyser build stores Java's enchantment registry.
            ItemData data = ItemTranslator.translateToBedrock(session, stack);
            int level = riptideLevel(data);
            if (level < 1) continue;
            // The first trident with Riptide is the one that was used.
            send(session, self, level);
            // The first launches of a run are logged, so a server where it still fails can say what it saw.
            if (decisions.incrementAndGet() <= 5) {
                logger.info("Riptide launch sent: level " + level + ", " + (isCustom(data) ? "custom" : "vanilla")
                        + " trident, swimming " + self.getFlag(EntityFlag.SWIMMING) + ", pitch " + self.getPitch());
            }
            return;
        }
    }

    /** The Riptide level in the {@code ench} list of the Bedrock item; 0 without one. */
    static int riptideLevel(ItemData data) {
        NbtMap tag = data == null ? null : data.getTag();
        if (tag == null) return 0;
        List<NbtMap> enchantments = tag.getList("ench", NbtType.COMPOUND);
        if (enchantments == null) return 0;
        for (NbtMap enchantment : enchantments) {
            if (enchantment.getShort("id") == BEDROCK_RIPTIDE) return enchantment.getShort("lvl");
        }
        return 0;
    }

    private static boolean isCustom(ItemData data) {
        return data != null && data.getDefinition() != null && !VANILLA_TRIDENT.equals(data.getDefinition().getIdentifier());
    }

    private static void send(GeyserSession session, SessionPlayerEntity self, int level) {
        double[] v = RiptideLaunch.velocity(self.getYaw(), self.getPitch(), level);
        SetEntityMotionPacket motion = new SetEntityMotionPacket();
        motion.setRuntimeEntityId(self.geyserId());
        motion.setMotion(Vector3f.from((float) v[0], (float) v[1], (float) v[2]));
        session.sendUpstreamPacket(motion);
    }

    private final class Hook extends PacketTranslator<ClientboundSetEntityDataPacket>
            implements com.siberanka.twilight.geyser.TranslatorChain.Link {
        private volatile PacketTranslator<? extends Packet> original;

        @SuppressWarnings("unchecked")
        @Override public void translate(GeyserSession session, ClientboundSetEntityDataPacket packet) {
            SessionPlayerEntity self = session.getPlayerEntity();
            boolean own = false, clientStarted = false;
            try {
                own = self != null && session.getEntityCache().getEntityByJavaId(packet.getEntityId()) == self;
                clientStarted = own && self.getFlag(EntityFlag.DAMAGE_NEARBY_MOBS);
            } catch (RuntimeException | LinkageError failure) {
                logFailure(failure);
            }
            ((PacketTranslator<ClientboundSetEntityDataPacket>) original).translate(session, packet);
            if (!own) return;
            try {
                after(session, self, clientStarted);
            } catch (RuntimeException | LinkageError failure) {
                logFailure(failure);
            }
        }

        private void logFailure(Throwable failure) {
            if (failureLogged.compareAndSet(false, true)) {
                logger.log(Level.WARNING, "Could not launch a Bedrock player using a Riptide trident; the player may "
                        + "only spin. Further failures are not logged.", failure);
            }
        }

        @Override public boolean shouldExecuteInEventLoop() {
            return original.shouldExecuteInEventLoop();
        }

        @Override public Object next() {
            return original;
        }
    }
}
