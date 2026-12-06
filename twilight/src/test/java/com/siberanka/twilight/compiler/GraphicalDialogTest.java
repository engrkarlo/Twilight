/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import com.siberanka.twilight.config.TwilightConfig;
import com.siberanka.twilight.dialog.DialogCatalog;
import com.siberanka.twilight.dialog.DialogScene;
import com.siberanka.twilight.source.ContentSource;
import com.siberanka.twilight.source.ResourceIndex;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class GraphicalDialogTest {
    @TempDir Path root;
    @Test void centersNegativeAdvancesAndRetainsNestedActions(){
        var glyphs=Map.of((int)'R',new DialogScene.Glyph("right",112,221,11,113),
                (int)'L',new DialogScene.Glyph("left",112,221,11,113),
                (int)'X',new DialogScene.Glyph(null,0,0,0,-225),
                (int)'Y',new DialogScene.Glyph(null,0,0,0,-112),
                (int)'N',new DialogScene.Glyph("arrow",16,16,10,17));
        Map<String,String> lang=Map.of("page","RXL Y\n%1$s","next","N","details","Next page");
        // The space in this fixture has a one-unit advance like the book font.
        var actual=new HashMap<>(glyphs);actual.put(32,new DialogScene.Glyph(null,0,0,0,1));
        var scene=new DialogScene(Map.of("demo:book",actual),null,lang::get);
        var raw=JsonParser.parseString("""
            {"type":"minecraft:multi_action","title":{"text":"Book"},"body":{"type":"minecraft:plain_message","width":211,
              "contents":{"translate":"page","font":"demo:book","with":[{"translate":"next",
               "click_event":{"action":"run_command","command":"trigger book.page set 2"},
               "hover_event":{"action":"show_text","value":{"translate":"details"}}}]}},
             "actions":[{"label":{"text":"Done"},"action":{"type":"run_command","command":"trigger book.close"}}]}
            """).getAsJsonObject();
        var page=scene.layout(raw);assertNotNull(page);
        var right=page.cells().stream().filter(x->"right".equals(x.texture())).findFirst().orElseThrow();
        var left=page.cells().stream().filter(x->"left".equals(x.texture())).findFirst().orElseThrow();
        var arrow=page.cells().stream().filter(x->"arrow".equals(x.texture())).findFirst().orElseThrow();
        assertEquals(112,right.x()-left.x());assertEquals(left.y(),right.y());
        assertTrue(arrow.x()>=left.x()&&arrow.x()+arrow.width()<=right.x()+right.width());
        assertEquals("trigger book.page set 2",arrow.action().get("command").getAsString());
        assertEquals("Next page",arrow.tooltip());assertTrue(arrow.clickable());
        assertEquals('b',arrow.wire().charAt(14));assertEquals('|',arrow.wire().charAt(15));
        assertFalse(left.clickable());
        assertEquals(0,page.cells().getLast().originalButton());
        assertTrue(arrow.wire().endsWith("arrow"));
    }
    @Test void glyphsAndVanillaFormFallbackArePackResources() throws Exception {
        Path source=root.resolve("source"),font=source.resolve("assets/demo/font/book.json"),
                texture=source.resolve("assets/demo/textures/book.png");
        Files.createDirectories(font.getParent());Files.createDirectories(texture.getParent());
        Files.writeString(font,"""
            {"providers":[{"type":"bitmap","file":"demo:book.png","height":16,"ascent":-2,"chars":["A"]},
             {"type":"space","advances":{"B":-17}}]}
            """);
        BufferedImage image=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        image.setRGB(15,15,0xffff0000);ImageIO.write(image,"png",texture.toFile());
        var config=new TwilightConfig(false,true,false,true,40,100,10_000_000,10_000,true,true,List.of(),"auto",false,false,3);
        Map<String,byte[]> files=new LinkedHashMap<>();List<String> notices=new ArrayList<>();
        try(var index=ResourceIndex.build(List.of(new ContentSource("test",ContentSource.Kind.RESOURCE_PACK,source,1)),config)){
            assertEquals(1,DialogCompiler.compile(index,files,notices));
        }
        assertTrue(files.containsKey("textures/twilight/dialog/g0001.png"));
        String ui=new String(files.get("ui/server_form.json"),java.nio.charset.StandardCharsets.UTF_8);
        var definition=JsonParser.parseString(ui).getAsJsonObject();
        assertEquals(1,definition.getAsJsonObject("main_screen_content").getAsJsonArray("controls").size());
        assertFalse(definition.has("long_form"));
        assertTrue(definition.has("twilight_native_form"));
        assertFalse(ui.contains("twilight_dialog_factory"));
        assertFalse(definition.has("custom_form"));
        assertTrue(ui.contains("server_form_factory"));
        var binding=definition.getAsJsonObject("twilight_dialog_slot").getAsJsonArray("controls")
            .get(0).getAsJsonObject().getAsJsonObject("kind_i").getAsJsonArray("bindings");
        assertEquals("always",binding.get(0).getAsJsonObject().get("binding_condition").getAsString());
        assertEquals("always",binding.get(1).getAsJsonObject().get("binding_condition").getAsString());
        assertTrue(ui.contains("button.form_button_click"));assertTrue(ui.contains("#anchored_offset_value_x"));
        assertTrue(ui.contains("#size_binding_x_absolute"));assertTrue(ui.contains("#size_binding_y_absolute"));
        assertTrue(ui.contains("property_bag"));assertTrue(ui.contains("#form_button_contents"));
        var route=definition.getAsJsonObject("twilight_dialog_route");
        assertEquals(196,route.getAsJsonArray("size").get(1).getAsInt());
        var slots=route.getAsJsonArray("controls").get(0).getAsJsonObject().getAsJsonObject("slots");
        assertEquals("collection_panel",slots.get("type").getAsString());
        assertEquals("100%",slots.getAsJsonArray("size").get(1).getAsString());
        var kinds=definition.getAsJsonObject("twilight_dialog_slot").getAsJsonArray("controls");
        var imageControl=kinds.get(0).getAsJsonObject().getAsJsonObject("kind_i").getAsJsonArray("controls")
            .get(0).getAsJsonObject().getAsJsonObject("art");
        assertTrue(imageControl.get("use_anchored_offset").getAsBoolean());
        assertTrue(imageControl.getAsJsonArray("bindings").toString().contains("0 +"));
        var button=kinds.get(1).getAsJsonObject().getAsJsonObject("kind_b").getAsJsonArray("controls")
            .get(1).getAsJsonObject().getAsJsonObject("click@common.button");
        assertEquals("button.form_button_click",button.get("$pressed_button_name").getAsString());
        assertFalse(button.has("button_mappings"));
        assertTrue(button.getAsJsonArray("bindings").toString().contains("collection_details"));
        var label=kinds.get(2).getAsJsonObject().getAsJsonObject("kind_t").getAsJsonArray("controls")
            .get(0).getAsJsonObject().getAsJsonObject("caption");
        assertEquals("#text",label.get("text").getAsString());
        assertTrue(ui.contains("#texture"));assertTrue(ui.contains("form_buttons"));
        files.put("twilight/geyser_item_mappings.json","""
            {"format_version":2,"items":{"minecraft:written_book":[
              {"bedrock_identifier":"twilight:dialog_book","components":{"!minecraft:written_book_content":{}}},
              {"bedrock_identifier":"twilight:normal_book","components":{"minecraft:enchantment_glint_override":false}}
            ],"minecraft:stick":[{"bedrock_identifier":"twilight:stick","components":{"!minecraft:written_book_content":{}}}]}}
            """.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Path pack=root.resolve("pack.zip");
        try(var zip=new ZipOutputStream(Files.newOutputStream(pack))){
            for(var entry:files.entrySet()){
                zip.putNextEntry(new ZipEntry(entry.getKey()));zip.write(entry.getValue());zip.closeEntry();
            }
        }
        var catalog=DialogCatalog.read(pack);assertNotNull(catalog);
        assertTrue(catalog.dialogBook("twilight:dialog_book"));
        assertFalse(catalog.dialogBook("twilight:normal_book"));
        assertFalse(catalog.dialogBook("twilight:stick"));
        assertFalse(catalog.dialogBook("minecraft:written_book"));
        var raw=JsonParser.parseString("""
            {"type":"notice","title":"Book","body":{"type":"plain_message","contents":{"font":"demo:book","text":"ABA"}},"action":{"label":"Done"}}
            """).getAsJsonObject();
        var page=catalog.scene("en_us",k->k).layout(raw);assertNotNull(page);
        assertEquals(2,page.cells().stream().filter(x->x.texture()!=null).count());
    }
    @Test void nativeDialogPacketPreservesOriginalActionAndExitIndex(){
        var raw=org.cloudburstmc.nbt.NbtMap.builder().putString("type","multi_action")
            .putString("after_action","none").putBoolean("can_close_with_escape",true)
            .putList("actions",org.cloudburstmc.nbt.NbtType.COMPOUND,List.of(
                org.cloudburstmc.nbt.NbtMap.builder().putString("label","Done").putCompound("action",
                    org.cloudburstmc.nbt.NbtMap.builder().putString("type","run_command").putString("command","trigger close").build()).build()))
            .putCompound("exit_action",org.cloudburstmc.nbt.NbtMap.builder().putString("label","Cancel").build()).build();
        JsonObject a=JsonParser.parseString("{\"type\":\"run_command\",\"command\":\"trigger page set 2\"}").getAsJsonObject();
        var cells=List.of(new DialogScene.Cell(1,2,16,16,"arrow",null,a,null,-1),
            new DialogScene.Cell(1,20,16,16,"ingredient",null,null,"Ingredient",-1),
            new DialogScene.Cell(10,40,50,17,null,"Done",null,null,0),
            new DialogScene.Cell(70,40,50,17,null,"Cancel",null,null,1));
        var n=com.siberanka.twilight.dialog.DialogPacketEncoder.encode(raw,new DialogScene.Page(cells,true));
        var actions=n.getList("actions",org.cloudburstmc.nbt.NbtType.COMPOUND);
        assertEquals(3,actions.size());
        assertEquals("trigger page set 2",actions.get(0).getCompound("action").getString("command"));
        assertEquals("trigger close",actions.get(2).getCompound("action").getString("command"));
        assertEquals("none",n.getString("after_action"));
        assertTrue(n.getCompound("exit_action").getString("label").endsWith("Cancel"));
        var back=actions.get(1).getCompound("action").getCompound("dialog").getCompound("action").getCompound("action").getCompound("dialog");
        assertEquals(DialogScene.TITLE,back.getString("title"));
        assertFalse(back.getList("actions",org.cloudburstmc.nbt.NbtType.COMPOUND).get(1).containsKey("action"));
    }
    @Test void nonDivisibleBookFontExtractsFloorCellsAndKeepsOriginalPixels() throws Exception {
        Path source=root.resolve("odd-grid"),font=source.resolve("assets/demo/font/book.json"),
            texture=source.resolve("assets/demo/textures/book.png");
        Files.createDirectories(font.getParent());Files.createDirectories(texture.getParent());
        JsonObject provider=new JsonObject();provider.addProperty("type","bitmap");
        provider.addProperty("file","demo:book.png");provider.addProperty("height",15);provider.addProperty("ascent",13);
        JsonArray chars=new JsonArray();chars.add("A"+"\0".repeat(15));chars.add("B"+"\0".repeat(15));
        for(int i=2;i<16;i++)chars.add("\0".repeat(16));
        provider.add("chars",chars);JsonArray providers=new JsonArray();providers.add(provider);
        JsonObject definition=new JsonObject();definition.add("providers",providers);Files.writeString(font,definition.toString());
        BufferedImage image=new BufferedImage(128,255,BufferedImage.TYPE_INT_ARGB);
        image.setRGB(7,14,0xffff0000);image.setRGB(0,15,0xff0000ff);image.setRGB(0,240,0xff00ff00);
        ImageIO.write(image,"png",texture.toFile());
        var config=new TwilightConfig(false,true,false,true,40,100,10_000_000,10_000,true,true,List.of(),"auto",false,false,3);
        Map<String,byte[]> files=new LinkedHashMap<>();List<String> notices=new ArrayList<>();
        try(var index=ResourceIndex.build(List.of(new ContentSource("test",ContentSource.Kind.RESOURCE_PACK,source,1)),config)){
            assertEquals(2,DialogCompiler.compile(index,files,notices));
        }
        var a=ImageIO.read(new java.io.ByteArrayInputStream(files.get("textures/twilight/dialog/g0001.png")));
        var b=ImageIO.read(new java.io.ByteArrayInputStream(files.get("textures/twilight/dialog/g0002.png")));
        assertEquals(8,a.getWidth());assertEquals(15,a.getHeight());
        assertEquals(0xffff0000,a.getRGB(7,14));assertEquals(0xff0000ff,b.getRGB(0,0));
        assertTrue(notices.stream().anyMatch(n->n.contains("truncates trailing pixels like Java")));
        var glyphs=JsonParser.parseString(new String(files.get(DialogCatalog.PATH),java.nio.charset.StandardCharsets.UTF_8))
            .getAsJsonObject().getAsJsonObject("fonts").getAsJsonObject("demo:book");
        assertEquals(9,glyphs.getAsJsonObject("65").get("advance").getAsInt());
        assertEquals(2,glyphs.getAsJsonObject("66").get("advance").getAsInt());
    }

    @Test void inputAndUnknownFontsKeepNativeForms(){
        var scene=new DialogScene(Map.of(),null,k->k);
        assertNull(scene.layout(JsonParser.parseString("""
            {"type":"multi_action","title":"Settings","inputs":[{"type":"text"}]}
            """).getAsJsonObject()));
        var unknown=new DialogScene(Map.of(),null,k->k);
        assertThrows(IllegalArgumentException.class,()->unknown.layout(JsonParser.parseString("""
            {"type":"notice","body":{"type":"plain_message","contents":{"font":"missing:font","text":"X"}}}
            """).getAsJsonObject()));
    }

    @Test void stabilizesPlateRimWithoutMovingUvOrSolidGeometry(){
        var rim=JsonParser.parseString("""
            {"origin":[-6,1,-6],"size":[12,0,12],"pivot":[-1,1,1],"rotation":[0,0,0],
            "uv":{"up":{"uv":[12,12],"uv_size":[-12,-12]},"down":{"uv":[12,12],"uv_size":[-12,12]},
                  "east":{"uv":[0,0],"uv_size":[12,0]}}}
            """).getAsJsonObject();
        var up=rim.getAsJsonObject("uv").get("up").deepCopy();
        BedrockPackCompiler.stabilizePlanarCube(rim);
        assertEquals(0.99,rim.getAsJsonArray("origin").get(1).getAsDouble(),1e-9);
        assertEquals(0.02,rim.getAsJsonArray("size").get(1).getAsDouble(),1e-9);
        assertEquals(up,rim.getAsJsonObject("uv").get("up"));
        assertFalse(rim.getAsJsonObject("uv").has("east"));
        assertEquals(1,rim.getAsJsonArray("pivot").get(1).getAsInt());
        var solid=JsonParser.parseString("{\"origin\":[-5,0,-5],\"size\":[10,1,10],\"uv\":{}}").getAsJsonObject();
        var original=solid.deepCopy();BedrockPackCompiler.stabilizePlanarCube(solid);assertEquals(original,solid);
    }

    @Test void spriteGridPreservesLargeRegisteredItemMenusAndOriginalExit(){
        var actions=new JsonArray();
        for(int i=0;i<141;i++){
            var action=new JsonObject();action.add("label",JsonParser.parseString("[{\"atlas\":\"minecraft:items\",\"sprite\":\"demo:item/one\"}]"));
            action.add("tooltip",new JsonPrimitive("Item "+i));actions.add(action);
        }
        var raw=JsonParser.parseString("{\"type\":\"minecraft:multi_action\",\"title\":\"Items\",\"columns\":16,\"exit_action\":{\"label\":\"Done\"}}").getAsJsonObject();
        raw.add("actions",actions);
        var page=new DialogScene(Map.of(),null,k->k,Map.of("demo:item/one","textures/twilight/dialog/s0001")).layout(raw);
        assertNotNull(page);
        var clickable=page.cells().stream().filter(x->x.originalButton()>=0).toList();
        assertEquals(142,clickable.size());
        for(int i=0;i<141;i++){
            assertEquals(i,clickable.get(i).originalButton());
            assertEquals("textures/twilight/dialog/s0001",clickable.get(i).texture());
        }
        assertEquals(141,clickable.getLast().originalButton());
    }

    @Test void wireCoordinatesAndKindsRoundTripForOverlappingArtworkAndActions(){
        var command=JsonParser.parseString("{\"type\":\"run_command\",\"command\":\"say clicked\"}").getAsJsonObject();
        var cells=List.of(
            new DialogScene.Cell(0,0,280,280,"textures/test/background",null,null,null,-1),
            new DialogScene.Cell(21,42,16,19,"textures/test/icon",null,command,null,-1),
            new DialogScene.Cell(99,5,34,9,null,"Text | with separator",null,null,-1),
            new DialogScene.Cell(12,33,88,13,null,"Details",null,"Detail",-1),
            new DialogScene.Cell(111,220,90,17,null,"Done",null,null,0));
        String kinds="ibtca";
        for(int j=0;j<cells.size();j++){
            var cell=cells.get(j);String wire=cell.wire();
            assertEquals(cell.x(),Integer.parseInt(wire.substring(2,5)));
            assertEquals(cell.y(),Integer.parseInt(wire.substring(5,8)));
            assertEquals(cell.width(),Integer.parseInt(wire.substring(8,11)));
            assertEquals(cell.height(),Integer.parseInt(wire.substring(11,14)));
            assertEquals(kinds.charAt(j),wire.charAt(14));
            assertEquals('|',wire.charAt(15));
            assertEquals(cell.texture()==null?cell.text():cell.texture(),wire.substring(16));
            assertTrue((cell.x()+cell.width())*0.7<=196.000001);
            assertTrue((cell.y()+cell.height())*0.7<=196.000001);
        }
    }
}
