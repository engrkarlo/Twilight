/*
 * Copyright (c) 2026 siberanka.
 * Licensed under the Twilight License (PolyForm Noncommercial 1.0.0 with additional terms); see LICENSE.
 */
package com.siberanka.twilight.compiler;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import javax.imageio.ImageIO;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * Builds a bounded RGB glyph bank. A glyph has one pre-coloured bitmap for each base colour;
 * Bedrock's legacy tint multiplies that bitmap at render time, avoiding per-message glyph allocation.
 */
final class RgbGlyphCompiler {
    static final String MANIFEST = "twilight/rgb-glyphs.json";
    private static final int[] HUES = {0,45,90,135,180,225,270,315};
    private static final float[] SATURATIONS = {.35f,.65f,.95f};
    private static final int[] NEUTRALS = {0xffffff,0xe0e0e0,0xc0c0c0,0xa0a0a0,0x808080,0x606060,0x404040,0x202020};
    private static final int[][][] SAFE_RANGES = {
            {{0x1400,0x14FF}}, {{0x1500,0x15FF}}, {{0x2800,0x28FF}},
            {{0x2900,0x29FF}}, {{0x2A00,0x2AFF}}, {{0xA500,0xA5FF}},
            {{0x1200,0x1248},{0x124A,0x124D},{0x1250,0x1256},{0x125A,0x125D},{0x1260,0x1288},{0x128A,0x128D},{0x1290,0x12B0},{0x12B2,0x12B5},{0x12B8,0x12BE},{0x12C2,0x12C5},{0x12C8,0x12D6},{0x12D8,0x12FF}},
            {{0x1300,0x1310},{0x1312,0x1315},{0x1318,0x135A},{0x1360,0x137C},{0x1380,0x1399},{0x13A0,0x13F4}},
            {{0x1F00,0x1F15},{0x1F18,0x1F1D},{0x1F20,0x1F45},{0x1F48,0x1F4D},{0x1F50,0x1F57},{0x1F5F,0x1F7D},{0x1F80,0x1FB4},{0x1FB6,0x1FBC},{0x1FC2,0x1FC4},{0x1FC6,0x1FCC},{0x1FD0,0x1FD3},{0x1FD6,0x1FDB},{0x1FE0,0x1FEC},{0x1FF2,0x1FF4},{0x1FF6,0x1FFC}},
            {{0x1E00,0x1EFF}}, {{0x2200,0x22FF}},
            {{0x2300,0x2319},{0x231C,0x2328},{0x232B,0x23E8}},
            {{0x2400,0x2426},{0x2440,0x244A},{0x2460,0x24FF}},
            {{0xA4D0,0xA4FF}},
            {{0xA600,0xA62B},{0xA640,0xA66E},{0xA680,0xA69D}},
            {{0x1D00,0x1DFF}},
            {{0xA700,0xA7FF}}
    };
    private static final int[] SAFE_PAGES = {0x14,0x15,0x28,0x29,0x2A,0xA5,0x12,0x13,0x1F,0x1E,0x22,0x23,0x24,0xA4,0xA6,0x1D,0xA7};
    private static final char FIRST_CHAR = '!';
    private static final char LAST_CHAR = '~';
    private RgbGlyphCompiler() {}

    static Result compile(Map<String, byte[]> packFiles, VanillaAssetCache vanillaAssets) throws IOException {
        TreeSet<Integer> occupied = new TreeSet<>();
        for (String path : packFiles.keySet()) {
            String lower = path.toLowerCase(Locale.ROOT);
            if (lower.matches("font/glyph_[0-9a-f]{2}\\.png")) occupied.add(Integer.parseInt(lower.substring(11,13),16));
        }
        List<Integer> codepoints = new ArrayList<>();
        for (int index=0; index<SAFE_PAGES.length; index++) {
            int page=SAFE_PAGES[index];
            if (occupied.contains(page)) continue;
            for (int[] range : SAFE_RANGES[index]) for (int cp=range[0]; cp<=range[1]; cp++) codepoints.add(cp);
        }
        int chars=LAST_CHAR-FIRST_CHAR+1, bases=HUES.length*SATURATIONS.length, slots=chars*bases;
        if (codepoints.size()<slots) return new Result(false,0,"RGB glyph bank skipped: not enough safe unused glyph slots (need "+slots+", found "+codepoints.size()+").");

        List<Integer> palette=new ArrayList<>();
        for(int hue:HUES) for(float saturation:SATURATIONS) palette.add(java.awt.Color.HSBtoRGB(hue/360f,saturation,1f)&0xffffff);
        for(int neutral:NEUTRALS) palette.add(neutral);
        BufferedImage vanillaAscii = null;
        if (vanillaAssets != null) {
            try {
                var ascii = vanillaAssets.readTexture("assets/minecraft/textures/font/ascii.png");
                if (ascii.isPresent()) vanillaAscii = ImageIO.read(new ByteArrayInputStream(ascii.get()));
            } catch (IOException unavailable) {
                // RGB glyphs remain usable with the deterministic AWT fallback when the vanilla cache is absent.
            }
        }
        Map<Integer,BufferedImage> sheets=new LinkedHashMap<>();
        JsonObject manifest=new JsonObject(); manifest.addProperty("version",1);
        JsonArray colors=new JsonArray(); palette.forEach(colors::add); manifest.add("base_colors",colors);
        JsonObject glyphs=new JsonObject(); int slot=0;
        for(int base=0;base<palette.size();base++) for(int cp=FIRST_CHAR;cp<=LAST_CHAR;cp++) {
            int code=codepoints.get(slot);
            BufferedImage sheet=sheets.computeIfAbsent(code>>>8,k->new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB));
            draw(sheet,code&255,(char)cp,palette.get(base),vanillaAscii);
            String key=Integer.toString(cp);
            JsonArray variants=glyphs.has(key)?glyphs.getAsJsonArray(key):new JsonArray();
            variants.add(code); glyphs.add(key,variants); slot++;
        }
        manifest.add("glyphs",glyphs);
        for(var entry:sheets.entrySet()) {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            if(!ImageIO.write(entry.getValue(),"png",bytes)) throw new IOException("PNG writer unavailable");
            packFiles.put("font/glyph_%02X.png".formatted(entry.getKey()),bytes.toByteArray());
        }
        packFiles.put(MANIFEST,manifest.toString().getBytes(StandardCharsets.UTF_8));
        return new Result(true,palette.size(),"RGB glyph bank generated: "+palette.size()+" base colours, "+chars+" ASCII glyphs, "+sheets.size()+" pages.");
    }

    private static void draw(BufferedImage sheet,int local,char character,int rgb,BufferedImage vanillaAscii) {
        BufferedImage mask=new BufferedImage(8,8,BufferedImage.TYPE_INT_ARGB);
        if (vanillaAscii != null && vanillaAscii.getWidth() >= 16 && vanillaAscii.getHeight() >= 16) {
            int cellWidth=vanillaAscii.getWidth()/16, cellHeight=vanillaAscii.getHeight()/16;
            int sx=(character&15)*cellWidth, sy=((character>>>4)&15)*cellHeight;
            for(int y=0;y<8;y++) for(int x=0;x<8;x++) {
                int px=sx+(x*cellWidth)/8, py=sy+(y*cellHeight)/8;
                if(px<vanillaAscii.getWidth()&&py<vanillaAscii.getHeight())
                    mask.setRGB(x,y,vanillaAscii.getRGB(px,py)&0xff000000);
            }
        } else {
            Graphics2D g=mask.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_OFF);
                g.setFont(new Font(Font.MONOSPACED,Font.PLAIN,8)); g.setColor(java.awt.Color.WHITE);
                g.drawString(String.valueOf(character),0,7);
            } finally { g.dispose(); }
        }
        int ox=(local&15)*8, oy=(local>>>4)*8;
        for(int y=0;y<8;y++) for(int x=0;x<8;x++) {
            int alpha=mask.getRGB(x,y)>>>24;
            if(alpha!=0) sheet.setRGB(ox+x,oy+y,alpha<<24|rgb);
        }
    }
    record Result(boolean enabled,int baseColors,String message) {}
}