package com.siberanka.twilight.text;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RgbGlyphTableTest {
    @Test void rewritesHexColoredAsciiUsingTintAndGlyph() {
        String json = """
                {"version":1,"base_colors":[16777215],"glyphs":{"65":[512]}}
                """;
        RgbGlyphTable table = RgbGlyphTable.parse(json);
        String rewritten = table.rewriteLegacy("\u00a7x\u00a7F\u00a7F\u00a7F\u00a7F\u00a7F\u00a7FA");
        assertEquals("\u00a7f\u0200", rewritten);
    }

    @Test void acceptsAmpersandHexFormats() {
        RgbGlyphTable table = RgbGlyphTable.parse("""
                {"version":1,"base_colors":[16777215],"glyphs":{"65":[512]}}
                """);
        assertEquals("\u00a7f\u0200", table.rewriteLegacy("&#FFFFFFA"));
        assertEquals("\u00a7f\u0200", table.rewriteLegacy("&x&F&F&F&F&F&FA"));
    }

    @Test void leavesUncoloredAndUnsupportedCharactersAlone() {
        RgbGlyphTable table = RgbGlyphTable.parse("""
                {"version":1,"base_colors":[16777215],"glyphs":{"65":[512]}}
                """);
        assertEquals("ABC", table.rewriteLegacy("ABC"));
        assertEquals("\u00a70😀",
                table.rewriteLegacy("\u00a7x\u00a70\u00a70\u00a70\u00a70\u00a70\u00a70😀"));
    }
}