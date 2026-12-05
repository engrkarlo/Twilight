package com.siberanka.twilight.network;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class HorseArmorSlotsTest {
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
