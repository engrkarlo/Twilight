package com.siberanka.twilight.compiler;
import com.google.gson.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MultipartBlockModelsTest {
    @Test void matchesNestedOrAndAndSelectsHighestWeight() {
        var condition=JsonParser.parseString("""
            {"AND":[{"north":"true"},{"OR":[{"up":"false"},{"down":"true"}]}]}
            """);
        assertTrue(MultipartBlockModels.matches(condition,Map.of("north","true","up","false","down","false"),0));
        assertFalse(MultipartBlockModels.matches(condition,Map.of("north","true","up","true","down","false"),0));
        assertEquals("demo:b",MultipartBlockModels.choose(JsonParser.parseString("""
            [{"model":"demo:a","weight":2},{"model":"demo:b","weight":3}]
            """)).get("model").getAsString());
    }
    @Test void rotatesNorthFaceToEast() {
        JsonArray elements=JsonParser.parseString("""
            [{"from":[2,2,0],"to":[14,14,2],"faces":{"north":{"texture":"#t"}}}]
            """).getAsJsonArray();
        var model=new ResolvedJavaModel("demo:part",elements,Map.of("t","demo:block/part"),new JsonObject(),false,false);
        JsonObject e=MultipartBlockModels.rotate(model,0,90,false).elements().get(0).getAsJsonObject();
        assertTrue(e.getAsJsonObject("faces").has("east"));
        assertEquals(14.0,e.getAsJsonArray("from").get(0).getAsDouble());
        assertEquals(16.0,e.getAsJsonArray("to").get(0).getAsDouble());
    }
    @Test void chorusDomainsAreComplete() {
        assertEquals(64,CustomBlockCompiler.expand(CustomBlockCompiler.BLOCKS.get("chorus_plant"),"").size());
        assertEquals(6,CustomBlockCompiler.expand(CustomBlockCompiler.BLOCKS.get("chorus_flower"),"").size());
    }
}
