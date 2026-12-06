package com.siberanka.twilight.integration.display;
import org.junit.jupiter.api.Test;
import com.google.gson.JsonParser;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class DatapackDisplaySelectorTest {
    @Test void independentGrowthStagesAndOpenClosedModels() throws Exception{
        var a=new DisplayIndex.Variant(1,null);var b=new DisplayIndex.Variant(2,null);var c=new DisplayIndex.Variant(3,null);
        var rules=DatapackDisplaySelector.read(JsonParser.parseString("""
            {"minecraft:barrier|demo:crop":[
              {"item":"twilight:a","priority":1,"predicates":[{"type":"range_dispatch","property":"custom_model_data","threshold":0}]},
              {"item":"twilight:b","priority":2,"predicates":[{"type":"range_dispatch","property":"custom_model_data","threshold":3}]},
              {"item":"twilight:c","priority":3,"predicates":[{"type":"range_dispatch","property":"custom_model_data","threshold":7}]}],
             "minecraft:barrier|demo:pot":[
              {"item":"twilight:a","priority":0,"predicates":[{"type":"condition","property":"custom_model_data","expected":false}]},
              {"item":"twilight:b","priority":1,"predicates":[{"type":"condition","property":"custom_model_data","expected":true}]}]}
            """).getAsJsonObject(),Map.of("twilight:a",a,"twilight:b",b,"twilight:c",c));
        var crop=rules.get("minecraft:barrier|demo:crop");
        assertSame(a,DatapackDisplaySelector.select(crop,List.of(),List.of(),List.of()));
        assertSame(b,DatapackDisplaySelector.select(crop,List.of(),List.of(5f),List.of()));
        assertSame(c,DatapackDisplaySelector.select(crop,List.of(),List.of(7f),List.of()));
        var pot=rules.get("minecraft:barrier|demo:pot");
        assertSame(a,DatapackDisplaySelector.select(pot,List.of(),List.of(),List.of()));
        assertSame(b,DatapackDisplaySelector.select(pot,List.of(true),List.of(),List.of()));
    }
}
