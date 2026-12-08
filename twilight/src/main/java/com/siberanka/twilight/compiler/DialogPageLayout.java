/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.siberanka.twilight.dialog.GraphicalBody;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;

/** Resolve an already evaluated Java page using only assets in this session's deployed pack. */
public final class DialogPageLayout {
    public static final String PATH = "twilight/dialog-pages-v2.json";
    public static final int LIMIT = 192;
    public record Sprite(String texture, int x, int y, int width, int height, int rgb) {}
    public record Page(int width, int height, List<Sprite> sprites) {}
    private final com.siberanka.twilight.dialog.DialogGlyphCatalog metrics;
    private final Map<String,JsonObject> variants=new java.util.HashMap<>();
    private final Map<String,String> language;
    private final Map<String,Map<String,String>> locales;
    private final boolean hitTargets;
    public boolean supportsHitTargets(){return hitTargets;}

    DialogPageLayout(JsonObject fonts, Map<String,String> language) {
        this(fonts,language,Map.of(),false,ignored->true);
    }

    private DialogPageLayout(JsonObject fonts, Map<String,String> language,
                             Map<String,Map<String,String>> locales, boolean hitTargets, java.util.function.Predicate<String> textureExists) {
        var root=new JsonObject();
        root.addProperty("format",2);
        root.add("fonts",fonts);
        metrics=com.siberanka.twilight.dialog.DialogGlyphCatalog.parse(root,textureExists);
        for(var font:fonts.entrySet())for(var entry:font.getValue().getAsJsonObject().entrySet()){
            var glyph=entry.getValue().getAsJsonObject();
            if(!glyph.has("texture"))continue;
            String texture=glyph.get("texture").getAsString();
            if(!texture.matches("textures/twilight/dialog/[ag][0-9]{4}") ||
                    !textureExists.test(texture+".png"))continue;
            var valid=variants.computeIfAbsent(texture,ignored->new JsonObject());
            valid.addProperty("texture",texture);
            for(var color:glyph.entrySet()){
                if(!color.getKey().matches("[0-9a-f]{1,6}") || !color.getValue().isJsonPrimitive()
                        || !color.getValue().getAsJsonPrimitive().isString())continue;
                String tint=color.getValue().getAsString();
                if(tint.matches("textures/twilight/dialog/t[0-9]{4}") && textureExists.test(tint+".png"))
                    valid.addProperty(color.getKey(),tint);
            }
        }
        this.language = Map.copyOf(language);
        this.locales=Map.copyOf(locales);
        this.hitTargets=hitTargets;
    }

    public String translate(String key, String localized) {
        return localized != null && !localized.equals(key) ? localized : language.getOrDefault(key,key);
    }

    /** Use the active deployed resource-pack locale before the vanilla dictionary. */
    public String translate(String key,String locale,String localized){
        String normalized=locale==null?"en_us":locale.toLowerCase(java.util.Locale.ROOT);
        var exact=locales.getOrDefault(normalized,Map.of());
        if(exact.containsKey(key))return exact.get(key);
        if(normalized.equals("en_us")&&language.containsKey(key))return language.get(key);
        if(localized!=null&&!localized.equals(key))return localized;
        return locales.getOrDefault("en_us",Map.of()).getOrDefault(key,language.getOrDefault(key,key));
    }

    private static Map<String,Map<String,String>> readLocales(ZipFile zip) throws IOException {
        var result=new java.util.LinkedHashMap<String,Map<String,String>>();
        long total=0;
        var entries=zip.entries();
        while(entries.hasMoreElements()){
            var entry=entries.nextElement();
            String name=entry.getName();
            if(!name.matches("twilight/lang/[a-z]{2,3}_[a-z0-9]{2,4}\\.json"))continue;
            long size=entry.getSize();
            if(size<0||size>2*1024*1024||total+size>16*1024*1024||result.size()>=128)continue;
            try(var in=zip.getInputStream(entry)){
                byte[] data=in.readNBytes(2*1024*1024+1);
                if(data.length>2*1024*1024||total+data.length>16*1024*1024)continue;
                total+=data.length;
                var strings=new java.util.HashMap<String,String>();
                var root=JsonParser.parseString(new String(data,StandardCharsets.UTF_8)).getAsJsonObject();
                root.entrySet().forEach(e->{if(e.getValue().isJsonPrimitive()&&e.getValue().getAsJsonPrimitive().isString())
                    strings.put(e.getKey(),e.getValue().getAsString());});
                result.put(name.substring("twilight/lang/".length(),name.length()-5),Map.copyOf(strings));
            }catch(RuntimeException malformed){/* A bad optional locale cannot disable graphical pages. */}
        }
        return result;
    }

    public static DialogPageLayout read(Path pack) throws IOException {
        try (var zip = new ZipFile(pack.toFile())) {
            var entry = zip.getEntry(PATH);
            if (entry == null) return null;
            int limit = 8 * 1024 * 1024;
            if (entry.getSize() < 0 || entry.getSize() > limit) throw new IOException("dialog page catalog size");
            try (var in = zip.getInputStream(entry)) {
                byte[] bytes = in.readNBytes(limit + 1);
                if (bytes.length > limit) throw new IOException("dialog page catalog size");
                var root = JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
                var language = new java.util.HashMap<String,String>();
                root.getAsJsonObject("language").entrySet().forEach(e -> language.put(e.getKey(),e.getValue().getAsString()));
                return new DialogPageLayout(root.getAsJsonObject("fonts"), language,readLocales(zip),
                        root.has("hit_targets") && root.get("hit_targets").getAsInt()==1,
                        name->{var image=zip.getEntry(name);return image!=null&&!image.isDirectory();});
            }
        }
    }

    public String failureDetail(List<GraphicalBody.Run> runs) {
        for(var run:runs)for(int cp:run.text().codePoints().toArray()){
            if(cp=='\n')continue;
            var glyph=metrics.glyph(run.font(),cp);
            String location=run.font()+" U+"+Integer.toHexString(cp).toUpperCase(java.util.Locale.ROOT);
            if(glyph==null)return "missing glyph "+location;

        }
        return "layout "+com.siberanka.twilight.dialog.RuntimeGlyphLayout.layout(runs,metrics,1024,LIMIT).failure();
    }

    public record HitRegion(int x,int y,int width,int height,int layer,org.cloudburstmc.nbt.NbtMap button){}
    public record ResolvedPage(String reason,Page page,List<org.cloudburstmc.nbt.NbtMap> artworkActions,
                               List<HitRegion> hitRegions) {
        public ResolvedPage { artworkActions=List.copyOf(artworkActions);hitRegions=List.copyOf(hitRegions); }
        public ResolvedPage(String reason,Page page,List<org.cloudburstmc.nbt.NbtMap> artworkActions){
            this(reason,page,artworkActions,List.of());
        }
    }

    /** The shared runtime layout is authoritative for the live renderer too. The
     * carrier has its own smaller draw budget and a provisional stacked-body layout. */
    public ResolvedPage resolve(org.cloudburstmc.nbt.NbtMap original,
                                java.util.function.Function<String,String> translations) {
        var result=com.siberanka.twilight.dialog.RuntimeDialogLayout.resolve(original,metrics,translations);
        if(result.page()==null)return new ResolvedPage(result.status().name()+
                (result.detail().isEmpty()?"":": "+result.detail()),null,List.of());
        var bodies=result.page().bodies();
        if(result.page().drawCount()>LIMIT)return new ResolvedPage("DRAW_CAPACITY",null,List.of());
        int width=0,height=0;
        for(var body:bodies){
            width=Math.max(width,body.layout().width());
            height+=body.layout().height();
        }
        height+=Math.max(0,bodies.size()-1)*4;
        if(width<1 || height<1 || width>1024 || height>1024)
            return new ResolvedPage("PAGE_BOUNDS",null,List.of());
        var sprites=new ArrayList<Sprite>();
        var regions=new ArrayList<HitRegion>();
        int y=0;
        for(var body:bodies){
            var part=body.layout();
            var page=toPage(part);
            if(page==null)return new ResolvedPage("UNAVAILABLE_TEXTURE",null,List.of());
            int x=(width-page.width())/2;
            int baseLayer=sprites.size();
            for(var sprite:page.sprites())sprites.add(new Sprite(sprite.texture(),sprite.x()+x,
                    sprite.y()+y,sprite.width(),sprite.height(),sprite.rgb()));
            for(var region:body.hitRegions())regions.add(new HitRegion(region.x()-part.minX()+x,
                    region.y()-part.minY()+y,region.width(),region.height(),baseLayer+region.layer(),region.button()));
            y+=page.height()+4;
        }
        return new ResolvedPage("READY",new Page(width,height,List.copyOf(sprites)),result.page().artworkActions(),regions);
    }

    public Page layout(List<GraphicalBody.Run> runs) {
        var result=com.siberanka.twilight.dialog.RuntimeGlyphLayout.layout(runs,metrics,1024,LIMIT);
        return result.supported()?toPage(result.layout()):null;
    }

    private Page toPage(com.siberanka.twilight.dialog.RuntimeGlyphLayout.Layout layout) {
        var sprites=new ArrayList<Sprite>();
        for(var draw:layout.draws()){
            var colors=variants.get(draw.texture());
            String key=draw.rgb()==0xffffff?"texture":Integer.toHexString(draw.rgb());
            // A tint omitted by the pack budget can still display the original artwork.
            if(colors==null)return null; // no valid texture for this carrier
            if(!colors.has(key))key="texture";
            sprites.add(new Sprite(colors.get(key).getAsString(),draw.x()-layout.minX(),draw.y()-layout.minY(),
                    draw.width(),draw.height(),draw.rgb()));
        }
        return new Page(layout.width(),layout.height(),List.copyOf(sprites));
    }
}
