package com.siberanka.twilight.source;
import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class MacroDisplayDiscoveryTest {
    @Test void followsCrossNamespaceLiteralModelForwardingOnlyToDisplayCarriers(){
        var discovery=new MacroDisplayDiscovery();
        discovery.accept("data/effects/function/cast.mcfunction",
                "execute positioned ~ ~ ~ run function engine:spawn {model:\"effects:flash\"}");
        discovery.accept("data/engine/function/spawn.mcfunction",
                "$execute summon item_display run function engine:settings {model:'$(model)'}");
        discovery.accept("data/engine/function/settings.mcfunction",
                "$data merge entity @s {item:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":'$(model)'}}}");
        discovery.accept("data/effects/function/unrelated.mcfunction",
                "function engine:not_display {model:\"effects:unused\"}");
        discovery.accept("data/engine/function/not_display.mcfunction",
                "$data merge entity @s {item:{id:\"minecraft:stick\",components:{item_model:'$(model)'}}}");
        assertEquals(Set.of(new MacroDisplayDiscovery.Mapping("minecraft:paper","effects:flash","data/effects/function/cast.mcfunction")),discovery.finish());
    }
}
