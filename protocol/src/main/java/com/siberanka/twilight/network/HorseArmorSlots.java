/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.network;

import com.google.gson.*;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import java.nio.file.Path;
import java.util.*;
import java.util.logging.Logger;
import java.util.zip.ZipFile;

/** Extends only the horse armor acceptedItems in Geyser's outgoing mount UI; Java still validates equipment. */
public final class HorseArmorSlots {
    private static final Set<String> VANILLA = Set.of("minecraft:horsearmorleather", "minecraft:horsearmoriron",
        "minecraft:horsearmorgold", "minecraft:horsearmordiamond", "minecraft:copper_horse_armor",
        "minecraft:netherite_horse_armor", "minecraft:leather_horse_armor", "minecraft:iron_horse_armor",
        "minecraft:golden_horse_armor", "minecraft:diamond_horse_armor");
    private HorseArmorSlots() {}
    public static Set<String> read(Path pack, Logger logger) {
        try (ZipFile zip = new ZipFile(pack.toFile())) {
            var entry = zip.getEntry("twilight/geyser_item_mappings.json");
            if (entry == null || entry.getSize() > 8 * 1024 * 1024) return Set.of();
            try (var reader = new java.io.InputStreamReader(zip.getInputStream(entry), java.nio.charset.StandardCharsets.UTF_8)) {
                JsonObject items = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("items");
                Set<String> result = new TreeSet<>();
                for (var item : items.entrySet()) {
                    if (!VANILLA.contains(item.getKey())) continue;
                    for (var mapping : item.getValue().getAsJsonArray()) {
                        JsonElement id = mapping.getAsJsonObject().get("bedrock_identifier");
                        if (id != null && id.getAsString().startsWith("twilight:")) result.add(id.getAsString());
                    }
                }
                return Set.copyOf(result);
            }
        } catch (Exception failure) {
            logger.fine("Horse armor mapping unavailable: " + failure.getMessage());
            return Set.of();
        }
    }
    public static void patch(BedrockPacket packet, Set<String> custom) {
        if (custom.isEmpty() || !packet.getClass().getSimpleName().equals("UpdateEquipPacket")) return;
        try {
            var getter = packet.getClass().getMethod("getTag");
            if (!(getter.invoke(packet) instanceof NbtMap original)) return;
            NbtMap updated = rewrite(original, custom);
            if (updated != original) packet.getClass().getMethod("setTag", NbtMap.class).invoke(packet, updated);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Unknown protocol shape: leave the packet untouched.
        }
    }
    static NbtMap rewrite(NbtMap original, Set<String> custom) {
        var builder = original.toBuilder();
        boolean changed = false;
        for (var entry : original.entrySet()) {
            Object value = entry.getValue();
            if (entry.getKey().equals("acceptedItems") && value instanceof List<?> list && !list.isEmpty()) {
                if (list.stream().allMatch(String.class::isInstance) && list.stream().anyMatch(VANILLA::contains)) {
                    Set<String> all = new LinkedHashSet<>();
                    list.forEach(v -> all.add((String)v));
                    all.addAll(new TreeSet<>(custom));
                    builder.putList(entry.getKey(), NbtType.STRING, new ArrayList<>(all));
                    changed = true;
                } else if (list.stream().allMatch(NbtMap.class::isInstance)) {
                    List<NbtMap> all = new ArrayList<>();
                    list.forEach(v -> all.add((NbtMap)v));
                    String field = null;
                    NbtMap template = null;
                    for (NbtMap item : all) {
                        for (var part : item.entrySet()) if (VANILLA.contains(part.getValue())) {
                            field = part.getKey(); template = item; break;
                        }
                        if (template != null) break;
                    }
                    // b1318 wraps each item in {slotItem:{Name:..., Aux:32767}}.
                    // Only extend a slot with an actual vanilla horse armor entry.
                    NbtMap nested = all.stream().filter(item -> item.get("slotItem") instanceof NbtMap inner
                            && VANILLA.contains(inner.get("Name"))).findFirst().orElse(null);
                    if (nested != null) {
                        NbtMap inner = nested.getCompound("slotItem");
                        for (String id : new TreeSet<>(custom)) {
                            if (all.stream().noneMatch(item -> item.get("slotItem") instanceof NbtMap slot
                                    && id.equals(slot.get("Name")))) {
                                all.add(nested.toBuilder().putCompound("slotItem",
                                        inner.toBuilder().putString("Name", id).build()).build());
                                changed = true;
                            }
                        }
                        if (changed) builder.putList(entry.getKey(), NbtType.COMPOUND, all);
                    } else if (template != null) {
                        final String name = field;
                        for (String id : new TreeSet<>(custom)) {
                            if (all.stream().noneMatch(item -> id.equals(item.get(name)))) {
                                all.add(template.toBuilder().putString(name, id).build());
                            }
                        }
                        builder.putList(entry.getKey(), NbtType.COMPOUND, all);
                        changed = true;
                    }
                }
            } else if (value instanceof NbtMap compound) {
                NbtMap updated = rewrite(compound, custom);
                if (updated != compound) { builder.putCompound(entry.getKey(), updated); changed = true; }
            } else if (value instanceof List<?> list && !list.isEmpty() && list.stream().allMatch(NbtMap.class::isInstance)) {
                List<NbtMap> all = new ArrayList<>();
                boolean childChanged = false;
                for (Object element : list) {
                    NbtMap old = (NbtMap)element, next = rewrite(old, custom);
                    all.add(next); childChanged |= old != next;
                }
                if (childChanged) { builder.putList(entry.getKey(), NbtType.COMPOUND, all); changed = true; }
            }
        }
        return changed ? builder.build() : original;
    }
}
