package com.siberanka.twilight.text;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RgbGradientTest {
    @Test void parsesShortAndLongHex() {
        assertEquals(0xff00aa, RgbGradient.parse("#f0a").packed());
        assertEquals(0x12abef, RgbGradient.parse("12ABEF").packed());
    }
    @Test void samplesUnicodeCodePointsEvenly() {
        var samples = RgbGradient.sample("A😀B", List.of(RgbGradient.parse("#000000"), RgbGradient.parse("#ffffff")));
        assertEquals(3, samples.size());
        assertEquals(0x000000, samples.get(0).color().packed());
        assertEquals(0xbcbcbc, samples.get(1).color().packed());
        assertEquals(0xffffff, samples.get(2).color().packed());
        assertEquals(0x1f600, samples.get(1).codePoint());
    }
    @Test void handlesMultipleStopsAndSingleCharacter() {
        var samples = RgbGradient.sample("ab", List.of(RgbGradient.parse("#ff0000"), RgbGradient.parse("#00ff00"), RgbGradient.parse("#0000ff")));
        assertEquals(0xff0000, samples.get(0).color().packed());
        assertEquals(0x0000ff, samples.get(1).color().packed());
        assertEquals(1, RgbGradient.sample("x", List.of(RgbGradient.parse("#123456"), RgbGradient.parse("#abcdef"))).size());
    }
    @Test void picksExactBedrockPaletteEntries() {
        assertEquals(12, RgbGradient.nearestBedrockColor(RgbGradient.parse("#ff5555")));
        assertEquals(15, RgbGradient.nearestBedrockColor(RgbGradient.parse("#ffffff")));
    }
    @Test void rejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> RgbGradient.parse("#12"));
        assertThrows(IllegalArgumentException.class, () -> RgbGradient.sample("x", List.of()));
    }
}
