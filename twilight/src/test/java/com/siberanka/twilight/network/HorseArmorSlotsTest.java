package com.siberanka.twilight.network;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class HorseArmorSlotsTest {
    @Test void handlesActualGeyser1318NestedMountSlot() {
        NbtMap slot = NbtMap.builder().putCompound("slotItem", NbtMap.builder()
                .putString("Name", "minecraft:horsearmoriron").putShort("Aux", (short)32767).build()).build();
        NbtMap armor = NbtMap.builder().putList("acceptedItems", NbtType.COMPOUND, List.of(slot))
                .putInt("slotNumber", 1).build();
        NbtMap original = NbtMap.builder().putList("slots", NbtType.COMPOUND, List.of(armor)).build();
        NbtMap result = HorseArmorSlots.rewrite(original, Set.of("twilight:reinforced"));
        NbtMap mapped = result.getList("slots", NbtType.COMPOUND).getFirst();
        var accepted = mapped.getList("acceptedItems", NbtType.COMPOUND);
        assertEquals(2, accepted.size());
        assertEquals("twilight:reinforced", accepted.get(1).getCompound("slotItem").getString("Name"));
        assertEquals(32767, accepted.get(1).getCompound("slotItem").getShort("Aux"));
        assertEquals(original.getList("slots", NbtType.COMPOUND).getFirst(), armor);
        assertEquals(result, HorseArmorSlots.rewrite(result, Set.of("twilight:reinforced")));
    }

    @Test void extendsArmorWithoutTouchingSaddle() {
        NbtMap armor = NbtMap.builder().putList("acceptedItems", NbtType.STRING, List.of("minecraft:horsearmorleather")).build();
        NbtMap saddle = NbtMap.builder().putList("acceptedItems", NbtType.STRING, List.of("minecraft:saddle")).build();
        NbtMap original = NbtMap.builder().putCompound("armor", armor).putCompound("saddle", saddle).build();
        NbtMap result = HorseArmorSlots.rewrite(original, Set.of("twilight:reinforced"));
        assertEquals(List.of("minecraft:horsearmorleather", "twilight:reinforced"), result.getCompound("armor").get("acceptedItems"));
        assertEquals(saddle, result.getCompound("saddle"));
        assertEquals(result, HorseArmorSlots.rewrite(result, Set.of("twilight:reinforced")));
    }
}
