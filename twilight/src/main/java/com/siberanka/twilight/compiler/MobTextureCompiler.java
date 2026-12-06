/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.*;
import com.siberanka.twilight.source.ResourceIndex;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.*;

/** Direct Java vanilla entity texture replacements, without changing native Bedrock entity behaviour. */
final class MobTextureCompiler {
    private static final String SOURCE="assets/minecraft/textures/entity/";
    record Result(int overrides, List<String> written, List<String> unsupported) {}
    private final ResourceIndex resources;
    private final BedrockReference reference;
    private final VanillaAssetCache vanilla;
    private final Map<String,byte[]> files;
    private final List<String> notices;
    private final List<String> written=new ArrayList<>();
    private final Set<String> consumed=new HashSet<>();

    MobTextureCompiler(ResourceIndex resources, BedrockReference reference, VanillaAssetCache vanilla,
                       Map<String,byte[]> files,List<String> notices) {
        this.resources=resources;this.reference=reference;this.vanilla=vanilla;this.files=files;this.notices=notices;
    }

    Result compile() {
        dragon();
        eye("enderman/enderman_eyes.png","enderman/enderman.png","textures/entity/enderman/enderman.tga",3);
        eye("phantom/phantom_eyes.png","phantom/phantom.png","textures/entity/phantom.tga",18);
        png("enderdragon/dragon_fireball.png","textures/items/dragon_fireball.png");
        png("shulker/shulker.png","textures/entity/shulker/shulker_undyed.png");
        for(String kind:List.of("normal","trapped","ender","christmas","copper","copper_exposed","copper_weathered","copper_oxidized"))chest(kind);
        List<String> unsupported=resources.pathsStartingWith(SOURCE).stream()
                .filter(p->p.endsWith(".png")&&!p.contains("/equipment/")&&!consumed.contains(p))
                .toList();
        for(String p:unsupported) notices.add("entity texture: no verified Bedrock UV mapping for "+p);
        return new Result(written.size(),List.copyOf(written),unsupported);
    }

    private void dragon() {
        String body="enderdragon/dragon.png",eyes="enderdragon/dragon_eyes.png";
        if(!has(body)&&!has(eyes))return;
        try {
            BufferedImage base=has(body)?image(body):nativeBody("textures/entity/dragon/dragon.tga",body);
            if(has(eyes)) {
                BufferedImage overlay=image(eyes);
                base=MobTga.composite(base,overlay);
                put("textures/entity/dragon/dragon_eyes.png",TextureSet.png(overlay));
                consumed.add(SOURCE+eyes);
            }
            put("textures/entity/dragon/dragon.tga",MobTga.write(base));
            if(has(body))consumed.add(SOURCE+body);
        }catch(IOException|RuntimeException failure){notices.add("entity texture dragon: "+failure.getMessage());}
    }

    private void eye(String overlay,String javaBody,String target,int mask) {
        if(!has(overlay)&&!has(javaBody))return;
        try {
            BufferedImage body=has(javaBody)?image(javaBody):nativeBody(target,javaBody);
            if(has(overlay))body=MobTga.eyes(body,image(overlay),mask);
            put(target,MobTga.write(body));
            if(has(javaBody))consumed.add(SOURCE+javaBody);
            if(has(overlay))consumed.add(SOURCE+overlay);
        }catch(IOException|RuntimeException failure){notices.add("entity texture "+overlay+": "+failure.getMessage());}
    }

    /** Single-chest UV layout shared by all chest variants.
     * Coordinate reference: GeyserMC PackConverter ChestNormalTransformer /
     * ChestInventoryTransformer (MIT), https://github.com/GeyserMC/PackConverter.
     * Pixel copy is implemented here directly; no external converter dependency. */
    private void chest(String kind){
        String source="chest/"+kind+".png";
        if(!has(source))return;
        try{
            BufferedImage original=image(source);
            var converted=chestAtlas(original);
            Map<String,byte[]> output=new LinkedHashMap<>();
            String bedrock=kind.equals("copper")?"copper_default":kind;
            output.put("textures/entity/chest/"+bedrock+".png",TextureSet.png(converted));
            String prefix=switch(kind){
                case "normal"->"chest";
                case "trapped"->"trapped_chest";
                case "ender"->"ender_chest";
                case "copper"->"copper_chest_inventory";
                case "copper_exposed"->"exposed_copper_chest_inventory";
                case "copper_weathered"->"weathered_copper_chest_inventory";
                case "copper_oxidized"->"oxidized_copper_chest_inventory";
                default->null;
            };
            if(prefix!=null){
                int scale=original.getWidth()/64;
                BufferedImage front=new BufferedImage(14*scale,14*scale,BufferedImage.TYPE_INT_ARGB);
                copyFace(original,front,14,14,14,5,0,0,scale,false,false);
                copyFace(original,front,14,34,14,9,0,5,scale,false,false);
                copyFace(original,front,1,1,2,4,6,3,scale,false,false);
                output.put("textures/blocks/"+prefix+"_front.png",TextureSet.png(front));
                if(!kind.equals("trapped")){
                    BufferedImage side=new BufferedImage(14*scale,14*scale,BufferedImage.TYPE_INT_ARGB);
                    copyFace(original,side,28,14,14,5,0,0,scale,false,false);
                    copyFace(original,side,28,34,14,9,0,5,scale,false,false);
                    BufferedImage top=new BufferedImage(14*scale,14*scale,BufferedImage.TYPE_INT_ARGB);
                    copyFace(original,top,28,0,14,14,0,0,scale,false,false);
                    output.put("textures/blocks/"+prefix+"_side.png",TextureSet.png(side));
                    output.put("textures/blocks/"+prefix+"_top.png",TextureSet.png(top));
                }
            }
            output.forEach(this::put);
            consumed.add(SOURCE+source);
        }catch(IOException|RuntimeException failure){notices.add("entity texture "+source+": "+failure.getMessage());}
    }

    static BufferedImage chestAtlas(BufferedImage input)throws IOException{
        int width=input.getWidth();
        if(width<64||width%64!=0||input.getHeight()!=width)throw new IOException("chest atlas must be square at an integral 64px scale");
        int scale=width/64;
        BufferedImage output=new BufferedImage(width,width,BufferedImage.TYPE_INT_ARGB);
        int[] sideOrder={0,42,28,14};
        for(int i=0;i<sideOrder.length;i++){
            copyFace(input,output,sideOrder[i],14,14,5,14*i,14,scale,true,true);
            copyFace(input,output,sideOrder[i],33,14,10,14*i,33,scale,true,true);
        }
        for(int row:new int[]{0,19}){
            copyFace(input,output,28,row,14,14,14,row,scale,false,true);
            copyFace(input,output,14,row,14,14,28,row,scale,false,true);
        }
        copyFace(input,output,0,0,6,6,0,0,scale,false,false);
        return output;
    }
    private static void copyFace(BufferedImage source,BufferedImage target,int sx,int sy,int w,int h,int dx,int dy,int scale,boolean flipX,boolean flipY){
        int width=w*scale,height=h*scale;
        for(int y=0;y<height;y++)for(int x=0;x<width;x++)
            target.setRGB(dx*scale+x,dy*scale+y,source.getRGB(sx*scale+(flipX?width-1-x:x),sy*scale+(flipY?height-1-y:y)));
    }

    private void png(String source,String target){
        if(!has(source))return;
        try{put(target,TextureSet.png(image(source)));consumed.add(SOURCE+source);}
        catch(IOException|RuntimeException failure){notices.add("entity texture "+source+": "+failure.getMessage());}
    }
    private boolean has(String source){return resources.find(SOURCE+source).isPresent();}
    private BufferedImage image(String source)throws IOException{
        return decode(resources.find(SOURCE+source).orElseThrow().readBytes());
    }
    private BufferedImage nativeBody(String target,String javaBody)throws IOException{
        var bytes=reference.read(target);
        if(bytes.isPresent())return MobTga.read(bytes.get());
        // Offline fallback uses the Java vanilla body when UV dimensions agree.
        if(vanilla!=null){
            var fallback=vanilla.readTexture(SOURCE+javaBody);
            if(fallback.isPresent()){
                notices.add("entity texture "+javaBody+": Bedrock reference unavailable; Java body UV fallback");
                return decode(fallback.get());
            }
        }
        throw new IOException("Native body is unavailable (enable vanilla asset downloads or supply cached reference)");
    }
    static BufferedImage decode(byte[] bytes)throws IOException{
        BufferedImage image=PngImages.read(bytes);
        if(image==null||image.getWidth()<=0||image.getHeight()<=0||
                (long)image.getWidth()*image.getHeight()>1_048_576)
            throw new IOException("Unsupported entity PNG dimensions");
        return image;
    }
    private void put(String path,byte[] bytes){files.put(path,bytes);written.add(path);}
}
