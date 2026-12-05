/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import com.siberanka.twilight.source.ResourceIndex;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.*;
import java.util.List;

/** Transparent, aligned emissive companion masks for ordinary item attachables.
 * The ordinary lit mesh and enchantment glint are never replaced. */
final class EmissiveLayers {
    private EmissiveLayers(){}
    static void apply(ResourceIndex resources, VanillaAssetCache vanilla,String safe,TextureSet atlas,
                      Set<String> sprites,JsonObject attachable,Map<String,byte[]> files,List<String> notices) throws IOException {
        apply(resources,vanilla,safe,atlas,sprites,attachable,files,notices,"Geometry.default",null);
    }
    static void apply(ResourceIndex resources, VanillaAssetCache vanilla,String safe,TextureSet atlas,
                      Set<String> sprites,JsonObject attachable,Map<String,byte[]> files,List<String> notices,
                      String geometry,JsonObject geometryArrays) throws IOException {
        // Build only if a real companion is present. Do not assume that every
        // animated texture or every bright-colored pixel is emissive.
        Map<String,String> companions=new LinkedHashMap<>();
        for(String sprite:sprites) {
            if(sprite.startsWith("tint#") || sprite.startsWith("skin#"))continue;
            for(String suffix:List.of("_e","_emissive")) {
                String candidate=sprite+suffix;
                if(resources.find(JavaModelResolver.texturePath(candidate)).isPresent()){
                    companions.put(sprite,candidate);break;
                }
            }
        }
        if(companions.isEmpty())return;
        if((long)atlas.width()*atlas.height()>TextureAnimation.MAX_PIXELS/2)
            throw new IOException("emissive atlas exceeds pixel budget");
        BufferedImage mask=new BufferedImage(atlas.width(),atlas.height(),BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=mask.createGraphics();
        List<TextureAnimation.Layer> tracks=new ArrayList<>();
        try {
            g.setComposite(AlphaComposite.Src);
            for(var e:companions.entrySet()){
                TextureSet.Region region=atlas.region(e.getKey());
                BufferedImage frame=TextureSet.frame(resources,e.getValue(),vanilla);
                if(Math.abs(frame.getWidth()*(double)region.height()/frame.getHeight()-region.width())>1.5){
                    notices.add(e.getValue()+": emissive mask aspect does not match its base texture");
                    continue;
                }
                g.drawImage(resize(frame,region.width(),region.height()),region.x(),region.y(),null);
                var animation=TextureSet.animatedSprite(resources,e.getValue(),vanilla);
                if(animation!=null)tracks.add(new TextureAnimation.Layer(
                        animation.layers().getFirst().track().map(im->resize(im,region.width(),region.height())),
                        region.x(),region.y()));
            }
        }finally{g.dispose();}
        var plan=tracks.isEmpty()?null:TextureAnimation.plan(new TextureAnimation.Animated(mask,tracks),false,TextureAnimation.MAX_ENTITY_STATES);
        if(plan==null && !tracks.isEmpty())notices.add(safe+": emissive animation exceeds budget; first mask frame retained");
        JsonObject d=attachable.getAsJsonObject("minecraft:attachable").getAsJsonObject("description");
        JsonArray refs=d.getAsJsonArray("render_controllers");
        // Alternate offhand geometries have independent atlases. The overlay is
        // confined to the ordinary geometry's existing renderer condition.
        String baseCondition=null;
        for(JsonElement e:refs){
            if(e.isJsonPrimitive())baseCondition="1.0";
            else for(var entry:e.getAsJsonObject().entrySet()){
                if(entry.getKey().endsWith("_ot")||entry.getKey().endsWith("_of"))continue;
                baseCondition=entry.getValue().getAsString();
            }
        }
        if(baseCondition==null)return;
        JsonObject controller=new JsonObject();
        controller.addProperty("geometry",geometry);
        if(geometryArrays!=null) {
            JsonObject arrays=new JsonObject();arrays.add("geometries",geometryArrays.deepCopy());controller.add("arrays",arrays);
        }
        JsonArray materials=new JsonArray();JsonObject mat=new JsonObject();
        mat.addProperty("*","Material.twilight_emissive");materials.add(mat);controller.add("materials",materials);
        d.getAsJsonObject("materials").addProperty("twilight_emissive","entity_emissive_alpha");
        JsonObject textures=d.getAsJsonObject("textures");
        JsonArray active=new JsonArray();
        if(plan==null){
            String path=store(mask,files);textures.addProperty("twilight_emissive",path);active.add("Texture.twilight_emissive");
        }else{
            JsonArray sequence=new JsonArray();
            for(int i=0;i<plan.states().size();i++)textures.addProperty("em"+i,store(plan.states().get(i),files));
            for(int n:plan.schedule())sequence.add("Texture.em"+n);
            JsonObject textureArrays=new JsonObject(),arrays=controller.has("arrays")?controller.getAsJsonObject("arrays"):new JsonObject();
            textureArrays.add("Array.emissive_frames",sequence);arrays.add("textures",textureArrays);controller.add("arrays",arrays);
            active.add(BedrockPackCompiler.frameExpression("Array.emissive_frames",plan));
            notices.addAll(plan.notes());
        }
        controller.add("textures",active);
        String id="controller.render.twilight."+safe+"_em";
        JsonObject defs=new JsonObject();defs.add(id,controller);
        JsonObject root=new JsonObject();root.addProperty("format_version","1.8.0");root.add("render_controllers",defs);
        files.put("render_controllers/"+safe+"_em.json",BedrockPackCompiler.jsonBytes(root));
        JsonObject condition=new JsonObject();condition.addProperty(id,baseCondition);refs.add(condition);
    }
    private static String store(BufferedImage frame,Map<String,byte[]> files) throws IOException{
        byte[] bytes=TextureSet.pngCompact(frame);
        String path=BedrockPackCompiler.animationTexture(bytes);
        files.putIfAbsent(path+".png",bytes);
        return path;
    }
    private static BufferedImage resize(BufferedImage in,int w,int h){
        if(in.getWidth()==w&&in.getHeight()==h)return in;
        BufferedImage out=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=out.createGraphics();
        try{g.setComposite(AlphaComposite.Src);g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);g.drawImage(in,0,0,w,h,null);}
        finally{g.dispose();}
        return out;
    }
}
