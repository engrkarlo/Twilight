/*
 * Copyright (c) 2026 siberanka.
 * Licensed under the Twilight License (PolyForm Noncommercial 1.0.0 with additional terms); see LICENSE.
 */
package com.siberanka.twilight.compiler;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.siberanka.twilight.compiler.BundledPacks.Pack;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class BundledPacksTest {
    @TempDir Path cache;

    private static final BundledPacks.Fetcher OFFLINE = (url, maximum) -> {
        throw new IOException("offline");
    };

    private static JsonObject json(byte[] bytes) {
        return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test void everyLocalPackIndexesFilesThatExistAndTheJarHoldsNoFontFiles() throws Exception {
        for (Pack pack : Pack.values()) {
            if (pack.remote()) continue;
            List<String> paths = BundledPacks.index(pack);
            assertFalse(paths.isEmpty(), pack.id());
            for (String path : paths) assertTrue(BundledPacks.read(pack, path).length > 0, pack.id() + "/" + path);
        }
        // The GPL font pack is downloaded, never shipped: only its pinned list is in the JAR.
        assertTrue(Pack.GEYSER_FONT_FIXER.remote());
        assertNotNull(BundledPacks.class.getResource("/bundled-packs/geyser-font-fixer/remote.txt"));
        assertNull(BundledPacks.class.getResource("/bundled-packs/geyser-font-fixer/files.txt"));
        assertNull(BundledPacks.class.getResource("/bundled-packs/geyser-font-fixer/font/glyph_00.png"));
        assertNull(BundledPacks.class.getResource("/bundled-packs/geyser-font-fixer/LICENSE"));
    }

    @Test void theRemoteListIsPinnedHashedAndSafe() throws Exception {
        String text;
        try (var input = BundledPacksTest.class.getResourceAsStream("/bundled-packs/geyser-font-fixer/remote.txt")) {
            text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        BundledPacks.Remote remote = BundledPacks.Remote.parse(text);
        assertTrue(remote.commit().matches("[0-9a-f]{40}"));
        assertTrue(remote.base().startsWith("https://raw.githubusercontent.com/Klisee/GeyserFontFixer/" + remote.commit() + "/"));
        assertEquals(27, remote.sha256().size());
        assertTrue(remote.sha256().containsKey("LICENSE") && remote.sha256().containsKey("CREDITS"));
        assertEquals(25, remote.sha256().keySet().stream().filter(path -> path.startsWith("font/")).count());
    }

    @Test void remoteListsWithAnUnpinnedBaseOrUnsafePathAreRejected() {
        String hash = "a".repeat(64), commit = "b".repeat(40);
        String base = "base=https://raw.githubusercontent.com/o/r/" + commit + "/\n";
        assertDoesNotThrow(() -> BundledPacks.Remote.parse("commit=" + commit + "\n" + base + hash + " font/a.png\n"));
        assertThrows(IOException.class, () -> BundledPacks.Remote.parse("commit=" + commit + "\n"
                + "base=http://raw.githubusercontent.com/o/r/" + commit + "/\n" + hash + " font/a.png\n"));
        assertThrows(IOException.class, () -> BundledPacks.Remote.parse("commit=" + commit + "\n"
                + "base=https://example.com/o/r/" + commit + "/\n" + hash + " font/a.png\n"));
        assertThrows(IOException.class, () -> BundledPacks.Remote.parse("commit=main\n" + base + hash + " font/a.png\n"));
        assertThrows(IOException.class, () -> BundledPacks.Remote.parse("commit=" + commit + "\n" + base + hash + " ../a.png\n"));
        assertThrows(IOException.class, () -> BundledPacks.Remote.parse("commit=" + commit + "\n" + base + "xyz font/a.png\n"));
    }

    @Test void localPacksFillAnEmptyPackWithoutAnyDownload() throws Exception {
        Map<String, byte[]> files = new TreeMap<>();
        List<String> notices = BundledPacks.apply(EnumSet.of(Pack.FLAT_GLASS_PANES, Pack.NO_RED_SCOREBOARD_NUMBERS),
                files, cache, OFFLINE);
        assertEquals(2, notices.size());
        for (String ui : List.of("ui/ui_common.json", "ui/chat_screen.json", "ui/stonecutter_screen.json",
                "ui/trade_2_screen.json", "ui/scoreboards.json")) {
            assertTrue(files.containsKey(ui), ui);
        }
        assertFalse(files.keySet().stream().anyMatch(path -> path.startsWith("font/")));
        assertFalse(json(files.get("ui/scoreboards.json")).getAsJsonObject("scoreboard_sidebar_score")
                .get("visible").getAsBoolean());
    }

    @Test void nothingIsAddedOrDownloadedWhenNothingIsSwitchedOn() throws Exception {
        Map<String, byte[]> files = new TreeMap<>();
        assertEquals(List.of(), BundledPacks.apply(EnumSet.noneOf(Pack.class), files, cache, OFFLINE));
        assertTrue(files.isEmpty());
    }

    /** A remote pack of two fake files whose hashes the test computes itself. */
    private static BundledPacks.Remote fake(Map<String, byte[]> served) throws Exception {
        String commit = "c".repeat(40);
        Map<String, String> hashes = new TreeMap<>();
        for (var entry : served.entrySet()) {
            hashes.put(entry.getKey(), HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(entry.getValue())));
        }
        return new BundledPacks.Remote(commit, "https://raw.githubusercontent.com/o/r/" + commit + "/", hashes);
    }

    @Test void downloadsAreVerifiedCachedAndReusedOffline() throws Exception {
        Map<String, byte[]> served = Map.of("font/glyph_00.png", new byte[]{1, 2, 3}, "LICENSE", new byte[]{4, 5});
        BundledPacks.Remote remote = fake(served);
        int[] calls = {0};
        BundledPacks.Fetcher fetcher = (url, maximum) -> {
            calls[0]++;
            return served.get(url.substring(remote.base().length()));
        };
        Map<String, byte[]> first = BundledPacks.download(remote, Pack.GEYSER_FONT_FIXER, cache, fetcher);
        assertEquals(2, calls[0]);
        assertEquals(java.util.Set.of("font/glyph_00.png"), first.keySet(), "licence files are cached, not merged");
        assertTrue(Files.isRegularFile(cache.resolve("geyser-font-fixer").resolve(remote.commit()).resolve("LICENSE")));

        Map<String, byte[]> second = BundledPacks.download(remote, Pack.GEYSER_FONT_FIXER, cache, OFFLINE);
        assertEquals(1, second.size());
        assertEquals(2, calls[0]);

        Files.write(cache.resolve("geyser-font-fixer").resolve(remote.commit()).resolve("font/glyph_00.png"), new byte[]{9});
        BundledPacks.download(remote, Pack.GEYSER_FONT_FIXER, cache, fetcher);
        assertEquals(3, calls[0], "a damaged cache file is downloaded again");
    }

    @Test void aDownloadThatDoesNotMatchItsHashIsRejectedAndNotCached() throws Exception {
        Map<String, byte[]> served = Map.of("font/glyph_00.png", new byte[]{1, 2, 3});
        BundledPacks.Remote remote = fake(served);
        IOException failure = assertThrows(IOException.class, () -> BundledPacks.download(remote, Pack.GEYSER_FONT_FIXER,
                cache, (url, maximum) -> new byte[]{6, 6, 6}));
        assertTrue(failure.getMessage().contains("SHA-256"));
        assertFalse(Files.exists(cache.resolve("geyser-font-fixer").resolve(remote.commit()).resolve("font/glyph_00.png")));
    }

    @Test void aFailedDownloadSkipsThePackAndNeverFailsTheBuild() throws Exception {
        Map<String, byte[]> files = new TreeMap<>();
        List<String> notices = BundledPacks.apply(EnumSet.of(Pack.GEYSER_FONT_FIXER), files, cache, OFFLINE);
        assertTrue(files.isEmpty());
        assertEquals(1, notices.size());
        assertTrue(notices.get(0).contains("was not added") && notices.get(0).contains("offline"));
    }

    @Test void twilightsOwnFilesAndControlsWin() throws Exception {
        Map<String, byte[]> files = new TreeMap<>();
        files.put("ui/ui_common.json", ("{\"namespace\":\"common\",\"hotbar_grid_template\":{\"offset\":\"$x\"},"
                + "\"glass_pane_image\":{\"own\":true}}").getBytes(StandardCharsets.UTF_8));
        byte[] page = {1, 2, 3};
        files.put("font/glyph_A7.png", page);
        List<String> notices = BundledPacks.apply(EnumSet.of(Pack.FLAT_GLASS_PANES), files, cache, OFFLINE);

        JsonObject common = json(files.get("ui/ui_common.json"));
        assertTrue(common.has("hotbar_grid_template"));
        assertTrue(common.getAsJsonObject("glass_pane_image").has("own"));
        assertTrue(common.has("white_stained_glass_pane_image@common.icon_image_renderer"));
        assertTrue(Arrays.equals(page, files.get("font/glyph_A7.png")));
        assertEquals(1, notices.size());
    }

    @Test void aUiFileOfAnotherNamespaceIsLeftAlone() throws Exception {
        Map<String, byte[]> files = new TreeMap<>();
        byte[] other = "{\"namespace\":\"other\"}".getBytes(StandardCharsets.UTF_8);
        files.put("ui/ui_common.json", other);
        List<String> notices = BundledPacks.apply(EnumSet.of(Pack.FLAT_GLASS_PANES), files, cache, OFFLINE);
        assertTrue(Arrays.equals(other, files.get("ui/ui_common.json")));
        assertTrue(notices.stream().anyMatch(notice -> notice.contains("another namespace")));
    }

    @Test void switchesAreOffInTheDefaultsAndMatchTheirKeys() throws Exception {
        YamlConfiguration defaults;
        try (var input = BundledPacksTest.class.getResourceAsStream("/config.yml")) {
            defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
        for (Pack pack : Pack.values()) {
            assertTrue(defaults.isBoolean(pack.configKey()), pack.configKey());
            assertFalse(defaults.getBoolean(pack.configKey()), pack.configKey());
        }
        assertEquals(EnumSet.of(Pack.NO_RED_SCOREBOARD_NUMBERS),
                BundledPacks.selected(key -> key.equals("bundled-packs.no-red-scoreboard-numbers")));
    }

    @Test void everyBundledPackIsCreditedInTheNoticeAndTheDocs() throws Exception {
        String notices = Files.readString(Path.of("../THIRD_PARTY_NOTICES.md"), StandardCharsets.UTF_8);
        String docs = Files.readString(Path.of("../docs/BUNDLED_PACKS.md"), StandardCharsets.UTF_8);
        for (Pack pack : Pack.values()) {
            assertTrue(notices.contains(pack.title()), "THIRD_PARTY_NOTICES.md: " + pack.title());
            assertTrue(docs.contains(pack.configKey()), "docs/BUNDLED_PACKS.md: " + pack.configKey());
        }
        assertTrue(notices.contains("Klisee") && notices.contains("Monocraft") && notices.contains("DuneSciFye"));
    }
}
