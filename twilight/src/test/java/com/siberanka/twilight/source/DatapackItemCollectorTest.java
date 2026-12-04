package com.siberanka.twilight.source;

import com.siberanka.twilight.config.TwilightConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class DatapackItemCollectorTest {
    @TempDir Path root;
    private void write(String path, String content) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }
    @Test void discoversModernLootAndLiteralDisplaysWithoutRuntimeItems() throws Exception {
        write("assets/demo/items/wings.json", "{}");
        write("assets/demo/items/bone.json", "{}");
        write("data/demo/loot_table/wings.json", """
                {"pools":[{"entries":[{"type":"minecraft:item","name":"minecraft:elytra","modifier":[
                  {"type":"minecraft:set_components","components":{"minecraft:item_model":"demo:wings",
                  "minecraft:equippable":{"slot":"chest","asset_id":"demo:wings"}}}]}]}]}
                """);
        write("data/demo/function/spawn.mcfunction",
                "summon item_display ~ ~ ~ {item:{id:\"stick\",count:1,components:{item_model:\"demo:bone\"}}}\n"
                + "# summon item_display ~ ~ ~ {item:{id:\"stone\",components:{item_model:\"demo:bone\"}}}\n");
        TwilightConfig config = new TwilightConfig(false,true,false,false,40,100,10_000_000,1000,
                false,true,List.of(),"auto",false,false,3);
        try (ResourceIndex index = ResourceIndex.build(List.of(new ContentSource("fixture",
                ContentSource.Kind.DATAPACK,root,100)),config)) {
            var result = DatapackItemCollector.collect(index);
            assertEquals(2, result.items().size());
            var wings = result.items().stream().filter(i -> i.baseItem().equals("minecraft:elytra")).findFirst().orElseThrow();
            assertEquals("demo:wings", wings.equipment().orElseThrow().assetId().orElseThrow());
            assertEquals(Set.of("model=demo:bone"), result.displayModels());
        }
    }
}
