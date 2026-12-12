/*
 * Copyright (c) 2026 siberanka.
 * Licensed under the Twilight License (PolyForm Noncommercial 1.0.0 with additional terms); see LICENSE.
 */
package com.siberanka.twilight.integration.display;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class DisplayedItemsTest {
    @Test
    void learnsPlainVanillaItemsPlacedInInvisibleFrames() {
        assertEquals(List.of("item=minecraft:stone"), DisplayedItems.frameKeys(new ItemStack(Material.STONE)));
    }
}
