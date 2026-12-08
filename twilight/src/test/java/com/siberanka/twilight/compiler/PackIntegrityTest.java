package com.siberanka.twilight.compiler;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PackIntegrityTest {
    @Test void digestIncludesPathsAndIsIndependentOfOrder() {
        byte[] a = {1}, b = {2};
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("a", a); files.put("b", b);
        assertEquals(BedrockPackCompiler.contentDigest(files), BedrockPackCompiler.contentDigest(Map.of("b", b, "a", a)));
        assertNotEquals(BedrockPackCompiler.contentDigest(files), BedrockPackCompiler.contentDigest(Map.of("c", a, "b", b)));
    }

    @Test void decodedBudgetRejectsLargeTextures() throws IOException {
        byte[] png = new byte[24];
        png[0] = (byte)137; png[1] = 80; png[2] = 78; png[3] = 71;
        ByteBuffer.wrap(png).putInt(16, 4096).putInt(20, 4096);
        var files = new LinkedHashMap<String, byte[]>();
        files.put("textures/test.png", png);
        var stats = PackTextureOptimizer.optimize(files);
        assertThrows(IOException.class, () -> PackTextureOptimizer.checkBudget(stats, 63));
        assertDoesNotThrow(() -> PackTextureOptimizer.checkBudget(stats, 64));
        assertDoesNotThrow(() -> PackTextureOptimizer.checkBudget(stats, 0));
    }
}
