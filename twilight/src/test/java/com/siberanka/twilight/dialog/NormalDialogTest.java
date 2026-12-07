/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.util.List;
import net.kyori.adventure.key.Key;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.geysermc.mcprotocollib.protocol.data.game.RegistryEntry;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NormalDialogTest {
    private static NbtMap dialog(String type) {
        return NbtMap.builder().putString("type", type).putString("title", "Settings").build();
    }

    @Test void keepsTheOriginalTitleForLinksAndTheOriginalActionsForClicksAndEscape() {
        var action = NbtMap.builder().putString("type", "minecraft:custom").putString("id", "demo:save").build();
        var button = NbtMap.builder().putString("label", "Save").putCompound("action", action).build();
        var original = dialog("minecraft:multi_action").toBuilder().putInt("columns", 3)
                .putList("actions", NbtType.COMPOUND, List.of(button))
                .putCompound("exit_action", button).putBoolean("can_close_with_escape", false)
                .putString("after_action", "wait_for_response").build();
        var result = NormalDialog.decorate(original);
        assertEquals(DialogLayout.locked(DialogLayout.exitMarker(3)) + "Settings", result.getString("title"));
        assertEquals("Settings", result.getString("external_title"));
        assertEquals(original.get("actions"), result.get("actions"));
        assertEquals(action, result.getCompound("exit_action").getCompound("action"));
        assertEquals(DialogLayout.EXIT + "Save", result.getCompound("exit_action").getString("label"));
        assertFalse(result.getBoolean("can_close_with_escape"));
        assertEquals("wait_for_response", result.getString("after_action"));
        assertEquals("Settings", original.getString("title"));
        assertEquals("Save", original.getCompound("exit_action").getString("label"));
    }

    @Test void recognizesStandardTypesAndKeepsTranslatedTitlesAndInputOrder() {
        for (String type : List.of("notice", "confirmation", "multi_action", "dialog_list", "server_links")) {
            var title = NbtMap.builder().putString("translate", "demo.settings").putString("color", "gold").build();
            var field = NbtMap.builder().putString("type", "minecraft:text").putString("key", "name").build();
            var src = dialog("minecraft:" + type).toBuilder().putCompound("title", title)
                    .putString("external_title", "Link").putList("inputs", NbtType.COMPOUND, List.of(field)).build();
            var result = NormalDialog.decorate(src);
            var marked = result.getCompound("title");
            assertEquals(DialogLayout.inputMarker(), marked.getString("text"));
            assertEquals(List.of(title), marked.getList("extra", NbtType.COMPOUND));
            assertEquals(src.get("inputs"), result.get("inputs"));
            assertEquals("Link", result.getString("external_title"));
        }
        assertTrue(NormalDialog.decorate(dialog("notice")).getString("title").contains(DialogLayout.footerMarker(1)));
    }

    @Test void leavesGraphicalBodiesUnknownTypesAndUnsupportedLayoutsToGeyser() {
        var item = NbtMap.builder().putString("type", "minecraft:item").build();
        var font = NbtMap.builder().putString("font", "demo:art").putString("text", "x").build();
        var body = NbtMap.builder().putString("type", "plain_message").putCompound("contents", font).build();
        for (var src : List.of(dialog("demo:screen"), dialog("notice").toBuilder().putCompound("body", item).build(),
                dialog("notice").toBuilder().putList("body", NbtType.COMPOUND, List.of(body)).build(),
                dialog("multi_action").toBuilder().putInt("columns", 5).build())) {
            assertSame(src, NormalDialog.decorate(src));
        }
    }

    @Test void inlineDialogChainKeepsNativeActionsAndDecoratesChild() {
        var child = dialog("notice").toBuilder().putString("title", "Page 2").build();
        var action = NbtMap.builder().putString("type", "minecraft:show_dialog").putCompound("dialog", child).build();
        var button = NbtMap.builder().putString("label", "Next").putCompound("action", action).build();
        var original = dialog("notice").toBuilder().putCompound("action", button).build();
        var marked = NormalDialog.decorate(original);
        var next = marked.getCompound("action").getCompound("action");
        assertEquals("minecraft:show_dialog", next.getString("type"));
        assertEquals(DialogLayout.footerMarker(1) + "Page 2", next.getCompound("dialog").getString("title"));
        assertEquals("Page 2", original.getCompound("action").getCompound("action").getCompound("dialog").getString("title"));
        var reference = action.toBuilder().putString("dialog", "demo:next").build();
        var registered = original.toBuilder().putCompound("action", button.toBuilder().putCompound("action", reference).build()).build();
        assertEquals(reference, NormalDialog.decorate(registered).getCompound("action").getCompound("action"));
    }

    @Test void registryKeepsKeysOrdinalsAndKnownPackPlaceholders() throws Exception {
        var builtin = new RegistryEntry(Key.key("demo:known"), null);
        var normal = new RegistryEntry(Key.key("demo:message"), dialog("notice"));
        var other = new RegistryEntry(Key.key("demo:other"), dialog("demo:screen"));
        var entries = List.of(builtin, normal, other);
        var packet = new ClientboundRegistryDataPacket(Key.key("minecraft:dialog"), entries);
        var result = RegistryPacketAccess.decorate(packet);
        assertEquals(packet.getRegistry(), result.getRegistry());
        assertSame(builtin, result.getEntries().get(0));
        assertSame(other, result.getEntries().get(2));
        assertEquals(normal.getId(), result.getEntries().get(1).getId());
        assertNotEquals(normal.getData(), result.getEntries().get(1).getData());
        assertEquals(entries, packet.getEntries());
        var biomes = new ClientboundRegistryDataPacket(Key.key("minecraft:worldgen/biome"), entries);
        assertSame(biomes, RegistryPacketAccess.decorate(biomes));
    }
}
