package com.siberanka.twilight.integration.mob;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
class TridentProjectileBridgeTest {
    @Test void selectsCarriedModelAndLeavesUnmatchedVanilla() {
        var selectors=Map.of("model=demo:sandstorm",1,"cmd=42",2);
        assertEquals(1,TridentProjectileBridge.select(selectors,"demo:sandstorm",null));
        assertEquals(2,TridentProjectileBridge.select(selectors,null,42));
        assertEquals(0,TridentProjectileBridge.select(selectors,"minecraft:trident",null));
    }
}
