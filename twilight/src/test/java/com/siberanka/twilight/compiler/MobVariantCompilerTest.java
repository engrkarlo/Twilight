package com.siberanka.twilight.compiler;

import com.google.gson.*;
import com.siberanka.twilight.config.TwilightConfig;
import com.siberanka.twilight.integration.mob.MobSkinCatalog;
import com.siberanka.twilight.source.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.awt.image.BufferedImage;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MobVariantCompilerTest {
    @TempDir Path root;
    private void write(Path base,String path,String text)throws Exception{
        Path p=base.resolve(path);Files.createDirectories(p.getParent());Files.writeString(p,text);
    }
    private void png(Path base,String path)throws Exception{
        Path p=base.resolve(path);Files.createDirectories(p.getParent());
        Files.write(p,TextureSet.png(new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB)));
    }
    @Test void compilesNativeAndConditionalSkinsWithoutReplacingVanillaOutsideRules()throws Exception{
        Path source=root.resolve("pack"),cache=root.resolve("reference"),ref=cache.resolve(BedrockReference.REVISION);
        write(source,"data/demo/cow_variant/end.json","{\"asset_id\":\"demo:entity/cow/end\",\"baby_asset_id\":\"demo:entity/cow/end_baby\"}");
        png(source,"assets/demo/textures/entity/cow/end.png");png(source,"assets/demo/textures/entity/cow/end_baby.png");
        write(source,"assets/minecraft/optifine/mob/skeleton/skeleton.properties","skins.1=2\nbiomes.1=demo:frozen\n");
        png(source,"assets/minecraft/optifine/mob/skeleton/skeleton2.png");
        for(String mob:List.of("cow","skeleton")){
            String controller=mob.equals("cow")?"cow.v3":"skeleton";
            write(ref,"entity/"+mob+".entity.json","{\"minecraft:client_entity\":{\"description\":{\"identifier\":\"minecraft:"+mob+"\",\"textures\":{\"default\":\"textures/entity/"+mob+"\"},\"render_controllers\":[\"controller.render."+controller+"\"]}}}");
            write(ref,"render_controllers/"+controller+".render_controllers.json","{\"render_controllers\":{\"controller.render."+controller+"\":{\"geometry\":\"Geometry.default\",\"textures\":[\"Texture.default\"]}}}");
        }
        TwilightConfig config=new TwilightConfig(false,true,false,false,40,100,10_000_000,1000,false,true,List.of(),"auto",false,false,3);
        Map<String,byte[]> output=new HashMap<>();List<String> notices=new ArrayList<>();
        try(var index=ResourceIndex.build(List.of(new ContentSource("fixture",ContentSource.Kind.DATAPACK,source,100)),config)){
            var result=new MobVariantCompiler(index,new BedrockReference(cache,false),output,notices).compile();
            assertEquals(2,result.mobs(),notices.toString());
            assertEquals(2,result.skins());
            assertTrue(output.containsKey(MobSkinCatalog.PATH));
            assertTrue(output.containsKey("entity/cow.entity.json"));
            String controller=new String(output.get("render_controllers/twilight_mob_cow.json"),java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(controller.contains("query.is_baby"));assertTrue(controller.contains("Texture.default"));
            assertTrue(controller.contains("twilight:mob_skin"));
        }
    }
}
