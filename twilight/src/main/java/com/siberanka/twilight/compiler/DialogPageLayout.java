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

    DialogPageLayout(JsonObject fonts, Map<String,String> language) {
        var root=new JsonObject();
        root.addProperty("format",2);
        root.add("fonts",fonts);
        metrics=com.siberanka.twilight.dialog.DialogGlyphCatalog.parse(root,ignored->true);
        for(var font:fonts.entrySet())for(var entry:font.getValue().getAsJsonObject().entrySet()){
            var glyph=entry.getValue().getAsJsonObject();
            if(glyph.has("texture"))variants.put(glyph.get("texture").getAsString(),glyph);
        }
        this.language = Map.copyOf(language);
    }

    public String translate(String key, String localized) {
        return localized != null && !localized.equals(key) ? localized : language.getOrDefault(key,key);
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
                return new DialogPageLayout(root.getAsJsonObject("fonts"), language);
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

    public Page layout(List<GraphicalBody.Run> runs) {
        var result=com.siberanka.twilight.dialog.RuntimeGlyphLayout.layout(runs,metrics,1024,LIMIT);
        if(!result.supported())return null;
        var layout=result.layout();
        var sprites=new ArrayList<Sprite>();
        for(var draw:layout.draws()){
            var colors=variants.get(draw.texture());
            String key=draw.rgb()==0xffffff?"texture":Integer.toHexString(draw.rgb());
            // A tint omitted by the pack budget can still display the original artwork.
            if(!colors.has(key))key="texture";
            sprites.add(new Sprite(colors.get(key).getAsString(),draw.x()-layout.minX(),draw.y()-layout.minY(),
                    draw.width(),draw.height(),draw.rgb()));
        }
        return new Page(layout.width(),layout.height(),List.copyOf(sprites));
    }
}
