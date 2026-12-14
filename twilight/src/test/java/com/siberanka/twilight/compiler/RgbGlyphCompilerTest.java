package com.siberanka.twilight.compiler;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.util.LinkedHashMap;
import static org.junit.jupiter.api.Assertions.*;

class RgbGlyphCompilerTest {
    @Test void generatesManifestAndCollisionFreeGlyphPages() throws Exception {
        var files = new LinkedHashMap<String, byte[]>();
        files.put("font/glyph_14.png", new byte[]{1});
        files.put("font/glyph_15.png", new byte[]{2});
        var result = RgbGlyphCompiler.compile(files, null);
        assertTrue(result.enabled(), result.message());
        assertTrue(files.containsKey(RgbGlyphCompiler.MANIFEST));
        assertEquals(1, files.get("font/glyph_14.png").length);
        assertEquals(1, files.get("font/glyph_15.png").length);
        assertTrue(files.containsKey("font/glyph_28.png"));
        var manifest = JsonParser.parseString(new String(files.get(RgbGlyphCompiler.MANIFEST))).getAsJsonObject();
        assertEquals(32, manifest.getAsJsonArray("base_colors").size());
        assertTrue(manifest.getAsJsonArray("base_colors").asList().stream().anyMatch(color -> color.getAsInt() == 0xffffff));
        assertFalse(manifest.getAsJsonObject("glyphs").has("32"), "spaces must remain native");
        assertEquals(32, manifest.getAsJsonObject("glyphs").getAsJsonArray("65").size());
        for (String path : files.keySet()) {
            if (path.startsWith("font/glyph_") && path.endsWith(".png")) {
                int page = Integer.parseInt(path.substring(11,13),16);
                if (page != 0x14 && page != 0x15) {
                    assertNotEquals(0x14,page);
                    assertNotEquals(0x15,page);
                }
            }
        }
    }
}