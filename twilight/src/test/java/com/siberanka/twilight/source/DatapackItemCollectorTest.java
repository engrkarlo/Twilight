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
    @Test void discoversMacroBlockCarrierAndSkipsAppleDouble() throws Exception {
        write("assets/demo/items/light.json", "{}");
        write("data/demo/loot_table/light.json", """
                {"pools":[{"entries":[{"type":"item","name":"glow_item_frame","functions":[
                {"function":"set_components","components":{"item_model":"demo:light","entity_data":{
                "data":{"demo:block":{"model":"demo:light","block":"pearlescent_froglight","loot_table":"demo:light"}}}}}]}]}]}
                """);
        write("data/demo/function/place.mcfunction",
                "$summon minecraft:item_display ~ ~ ~ {item:{id:\"minecraft:stone\",components:{\"minecraft:item_model\":\"$(model)\"}}}");
        write("data/demo/loot_table/._light.json", "not JSON");
        TwilightConfig config = new TwilightConfig(false,true,false,false,40,100,10_000_000,1000,
                false,true,List.of(),"auto",false,false,3);
        try (ResourceIndex index = ResourceIndex.build(List.of(new ContentSource("fixture",
                ContentSource.Kind.DATAPACK,root,100)),config)) {
            var result = DatapackItemCollector.collect(index);
            assertEquals(2, result.items().size());
            assertEquals(1,result.macroBlockMappings());
            assertTrue(result.items().stream().anyMatch(i -> i.baseItem().equals("minecraft:stone")
                    && i.itemModel().orElse("").equals("demo:light")));
            assertEquals(Set.of("model=demo:light"),result.displayModels());
            assertTrue(result.notices().isEmpty(),result.notices().toString());
        }
    }

    @Test void discoversNamedDisplayComponentsStorageModelsAndExplicitLongUse() throws Exception {
        for(String model:List.of("crop","pot","stove","seed","book","pot_item"))write("assets/demo/items/"+model+".json","{}");
        write("data/demo/function/crops/place.mcfunction",
            "summon item_display ~ ~ ~ {item:{id:\"minecraft:barrier\",count:1,components:{\"minecraft:item_name\":{text:\"{Crop}\"},\"minecraft:custom_data\":{nested:{item_model:\"demo:wrong\"}},\"minecraft:item_model\":\"demo:crop\"}}}");
        write("data/demo/function/pot/macro.mcfunction",
            "$summon item_display ~ ~ ~ {item:{id:\"minecraft:barrier\",count:1,components:{\"minecraft:item_name\":$(name),\"minecraft:item_model\":\"$(model)\"}}}");
        write("data/demo/function/pot/variants/main.mcfunction","data modify storage demo:temp model set value \"demo:pot\"");
        write("data/demo/function/pot/variants/stove.mcfunction","data modify storage demo:temp model set value \"demo:stove\"");
        write("data/demo/loot_table/seed.json","""
            {"pools":[{"entries":[{"type":"minecraft:item","name":"minecraft:poisonous_potato","modifier":[
              {"type":"minecraft:set_components","components":{"minecraft:item_model":"demo:seed",
               "minecraft:consumable":{"consume_seconds":2147483648,"animation":"none"},
               "minecraft:food":{"nutrition":0,"saturation":0,"can_always_eat":true},
               "minecraft:use_effects":{"speed_multiplier":1}}}]}]}]}
            """);
        write("data/demo/loot_table/book.json","""
            {"pools":[{"entries":[{"type":"item","name":"written_book","functions":[{"function":"set_components","components":{
              "item_model":"demo:book","!written_book_content":{},"max_stack_size":1,"enchantment_glint_override":false}}]}]}]}
            """);
        write("data/demo/loot_table/pot.json","""
            {"pools":[{"entries":[{"type":"item","name":"player_head","functions":[{"function":"set_components","components":{
              "item_model":"demo:pot_item","!minecraft:equippable":{}}}]}]}]}
            """);
        var config=new TwilightConfig(false,true,false,false,40,100,10_000_000,1000,false,true,List.of(),"auto",false,false,3);
        try(var index=ResourceIndex.build(List.of(new ContentSource("fixture",ContentSource.Kind.DATAPACK,root,100)),config)){
            var r=DatapackItemCollector.collect(index);
            assertEquals(Set.of("model=demo:crop","model=demo:pot","model=demo:stove"),r.displayModels());
            assertEquals(6,r.items().size());
            var book=r.useComponents().get("minecraft:written_book|demo:book");
            assertTrue(book.has("!minecraft:written_book_content"));assertEquals(1,book.get("minecraft:max_stack_size").getAsInt());
            assertFalse(book.get("minecraft:enchantment_glint_override").getAsBoolean());
            assertTrue(r.useComponents().get("minecraft:player_head|demo:pot_item").has("!minecraft:equippable"));
            var use=r.useComponents().get("minecraft:poisonous_potato|demo:seed");
            assertNotNull(use);assertEquals(3600,use.getAsJsonObject("minecraft:consumable").get("consume_seconds").getAsInt());
            assertTrue(use.getAsJsonObject("minecraft:food").get("can_always_eat").getAsBoolean());
        }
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

    @Test void mapsOnlyGeyserSupportedConsumableAnimations() throws Exception {
        var supported=List.of("none","eat","drink","block","bow","spear","crossbow","spyglass","brush");
        var animations=new ArrayList<>(supported);
        animations.add("toot_horn");
        animations.add("future_animation");
        for(String animation:animations){
            write("assets/demo/items/"+animation+".json","{}");
            write("data/demo/loot_table/"+animation+".json","""
                {"pools":[{"entries":[{"type":"item","name":"poisonous_potato","functions":[
                  {"function":"set_components","components":{"item_model":"demo:%s",
                   "consumable":{"consume_seconds":7,"animation":"%s"}}}]}]}]}
                """.formatted(animation,animation));
        }
        var config=new TwilightConfig(false,true,false,false,40,100,10_000_000,1000,false,true,List.of(),"auto",false,false,3);
        try(var index=ResourceIndex.build(List.of(new ContentSource("fixture",ContentSource.Kind.DATAPACK,root,100)),config)){
            var result=DatapackItemCollector.collect(index);
            for(String animation:animations){
                var components=result.useComponents().get("minecraft:poisonous_potato|demo:"+animation);
                assertNotNull(components,animation);
                var consumable=components.getAsJsonObject("minecraft:consumable");
                assertEquals(supported.contains(animation)?animation:"none",consumable.get("animation").getAsString(),animation);
                assertEquals(7,consumable.get("consume_seconds").getAsInt());
            }
            assertTrue(result.notices().stream().anyMatch(n->n.contains("toot_horn")));
            assertTrue(result.notices().stream().anyMatch(n->n.contains("future_animation")));
        }
    }

    @Test void nestedLootTablesAndDottedStorageDiscoverActualCarriers() throws Exception {
        for(String model:List.of("base","colored","outer","inline","lectern"))
            write("assets/demo/items/"+model+".json","{}");
        write("data/demo/loot_table/base.json","""
            {"pools":[{"entries":[{"type":"item","name":"cookie","functions":[
              {"function":"set_components","components":{"item_model":"demo:base","food":{"nutrition":3}}}
            ]}]}]}
            """);
        write("data/demo/loot_table/color.json","""
            {"pools":[{"entries":[{"type":"loot_table","value":"demo:base","modifier":[
              {"type":"set_components","components":{"item_model":"demo:colored","food":{"nutrition":5}}}
            ]}]}]}
            """);
        write("data/demo/loot_table/outer.json","""
            {"pools":[{"entries":[{"type":"minecraft:loot_table","value":"demo:color","functions":[
              {"function":"set_components","components":{"item_model":"demo:outer"}}
            ]},{"type":"loot_table","value":{"pools":[{"entries":[{"type":"item","name":"bread"}]}]},
              "functions":[{"function":"set_components","components":{"item_model":"demo:inline"}}]
            }]}]}
            """);
        write("data/demo/loot_table/cycle.json","""
            {"pools":[{"entries":[{"type":"loot_table","value":"demo:cycle"}]}]}
            """);
        write("data/demo/function/lectern/choose.mcfunction",
            "data modify storage demo:temp lectern.model set value \"demo:lectern\"");
        write("data/demo/function/lectern/place.mcfunction",
            "$summon item_display ~ ~ ~ {item:{id:\"minecraft:barrier\",components:{\"minecraft:item_model\":\"$(model)\"}}}");
        var config=new TwilightConfig(false,true,false,false,40,100,10_000_000,1000,false,true,List.of(),"auto",false,false,3);
        try(var index=ResourceIndex.build(List.of(new ContentSource("fixture",ContentSource.Kind.DATAPACK,root,100)),config)){
            var result=DatapackItemCollector.collect(index);
            for(String model:List.of("base","colored","outer"))
                assertTrue(result.items().stream().anyMatch(i->i.baseItem().equals("minecraft:cookie")&&i.itemModel().orElse("").equals("demo:"+model)),model);
            assertEquals(5,result.useComponents().get("minecraft:cookie|demo:colored").getAsJsonObject("minecraft:food").get("nutrition").getAsInt());
            assertTrue(result.items().stream().anyMatch(i->i.baseItem().equals("minecraft:bread")&&i.itemModel().orElse("").equals("demo:inline")));
            assertTrue(result.items().stream().anyMatch(i->i.baseItem().equals("minecraft:barrier")&&i.itemModel().orElse("").equals("demo:lectern")));
            assertTrue(result.displayModels().contains("model=demo:lectern"));
        }
    }

    @Test void discoversLiteralEntityModelSwitchesWithoutCrossFamilyGuessing() throws Exception {
        for(String model:List.of("bowl/empty","bowl/full","unknown"))
            write("assets/demo/items/"+model+".json","{}");
        write("data/demo/function/bowl/spawn.mcfunction",
            "summon item_display ~ ~ ~ {item:{id:\"minecraft:barrier\",components:{\"minecraft:item_model\":\"demo:bowl/empty\"}}}");
        write("data/demo/function/bowl/update.mcfunction",
            "data modify entity @s item.components.\"minecraft:item_model\" set value \"demo:bowl/full\"");
        write("data/demo/function/other/update.mcfunction",
            "data modify entity @s item.components.\"minecraft:item_model\" set value \"demo:unknown\"");
        var config=new TwilightConfig(false,true,false,false,40,100,10_000_000,1000,false,true,List.of(),"auto",false,false,3);
        try(var index=ResourceIndex.build(List.of(new ContentSource("fixture",ContentSource.Kind.DATAPACK,root,100)),config)){
            var result=DatapackItemCollector.collect(index);
            assertTrue(result.items().stream().anyMatch(v->v.baseItem().equals("minecraft:barrier")&&v.itemModel().orElse("").equals("demo:bowl/full")));
            assertTrue(result.referencedModels().contains("demo:unknown"));
            assertFalse(result.items().stream().anyMatch(v->v.itemModel().orElse("").equals("demo:unknown")));
        }
    }
}
