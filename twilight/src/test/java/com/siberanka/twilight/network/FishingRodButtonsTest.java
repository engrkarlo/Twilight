package com.siberanka.twilight.network;
import com.google.gson.JsonParser;
import org.cloudburstmc.nbt.NbtMap;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
class FishingRodButtonsTest {
    @Test void readsIdleAndCastMappingsOnly() {
        var items=JsonParser.parseString("""
            {"minecraft:fishing_rod":[{"bedrock_identifier":"twilight:rod"},{"bedrock_identifier":"twilight:rod_cast","predicate":{"property":"fishing_rod_cast"}}],
            "minecraft:paper":[{"bedrock_identifier":"twilight:wings"}]}
            """).getAsJsonObject();
        assertEquals(Map.of("twilight:rod","action.interact.fishingcast","twilight:rod_cast","action.interact.fishingreel"),FishingRodButtons.selectors(items));
    }
    @Test void addsButtonWithoutMutatingOriginalComponents() {
        var input=NbtMap.builder().putCompound("components",NbtMap.builder()
                .putCompound("minecraft:icon",NbtMap.builder().putString("value","rod").build()).build()).build();
        var result=FishingRodButtons.rewrite(input,"action.interact.fishingcast");
        assertEquals("action.interact.fishingcast",result.getCompound("components").getCompound("minecraft:interact_button").getString("value"));
        assertEquals(input.getCompound("components").getCompound("minecraft:icon"),result.getCompound("components").getCompound("minecraft:icon"));
        assertFalse(input.getCompound("components").containsKey("minecraft:interact_button"));
        assertSame(result,FishingRodButtons.rewrite(result,"action.interact.fishingreel"));
    }
}
