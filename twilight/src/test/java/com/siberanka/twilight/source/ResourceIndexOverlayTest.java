package com.siberanka.twilight.source;

import com.siberanka.twilight.config.TwilightConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

class ResourceIndexOverlayTest {
    @TempDir Path root;
    private static final String ASSET = "assets/demo/models/test.json";
    private static final String METADATA = """
            {"overlays":{"entries":[
              {"directory":"old","formats":[15,36]},
              {"directory":"z_first","formats":{"min_inclusive":63,"max_inclusive":100}},
              {"directory":"a_last","min_format":[88,0],"max_format":[88,2]},
              {"directory":"future","min_format":[88,3],"max_format":100}]}}
            """;

    @Test void directoryAndReversedZipRespectDeclarationOrderAndExcludeInactiveAssets() throws Exception {
        Map<String, String> entries = entries();
        Path directory = root.resolve("directory");
        for (var entry : entries.entrySet()) {
            Path file = directory.resolve(entry.getKey());
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue());
        }
        Path archive = root.resolve("wrapped.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            for (String name : new ArrayList<>(entries.keySet()).reversed()) {
                zip.putNextEntry(new ZipEntry("wrapper/" + name));
                zip.write(entries.get(name).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        for (Path source : List.of(directory, archive)) {
            try (ResourceIndex index = ResourceIndex.build(sources(source), config(), ignored -> new ResourceIndex.PackFormat(88,1))) {
                assertEquals("last", index.find(ASSET).orElseThrow().readUtf8());
                assertEquals(List.of("last", "first", "base"), index.findAll(ASSET).stream().map(asset -> {
                    try { return asset.readUtf8(); } catch (Exception failure) { throw new RuntimeException(failure); }
                }).toList());
                assertTrue(index.find("assets/demo/models/old-only.json").isEmpty());
                assertTrue(index.find("assets/demo/models/future-only.json").isEmpty());
                assertTrue(index.find("assets/demo/models/undeclared.json").isEmpty());
            }
        }
    }

    @Test void selectsModernMinorVersionBoundariesAndLegacyRanges() throws Exception {
        Path directory = root.resolve("pack");
        for (var entry : entries().entrySet()) {
            Path file = directory.resolve(entry.getKey());
            Files.createDirectories(file.getParent()); Files.writeString(file, entry.getValue());
        }
        for (var sample : Map.of(new ResourceIndex.PackFormat(88,2), "last",
                new ResourceIndex.PackFormat(88,3), "future", new ResourceIndex.PackFormat(36,0), "old").entrySet()) {
            try (ResourceIndex index = ResourceIndex.build(sources(directory), config(), ignored -> sample.getKey())) {
                assertEquals(sample.getValue(), index.find(ASSET).orElseThrow().readUtf8());
            }
        }
        assertThrows(java.io.IOException.class, () -> ResourceIndex.build(sources(directory), config()));
    }

    @Test void sourceDiscoveryDoesNotReimportOverlayAsIndependentPack() throws Exception {
        Path provider = root.resolve("plugins/ModelEngine/resource pack");
        Files.createDirectories(provider.resolve("old/assets/demo"));
        Files.writeString(provider.resolve("pack.mcmeta"), METADATA);
        TwilightConfig discovery = new TwilightConfig(false,true,false,false,40,100,10_000_000,1000,
                false,true,List.of(),"auto",false,false,3);
        List<ContentSource> found = new SourceDiscovery(root, discovery).discover(Set.of());
        assertEquals(1, found.size());
        assertEquals(provider.toRealPath(), found.getFirst().path());
    }

    @Test void rejectsTraversalInOverlayDirectory() throws Exception {
        for (String name : List.of("../escape", ".", "..", "", "nested/path", "C:escape")) {
            Files.writeString(root.resolve("pack.mcmeta"),
                    "{\"overlays\":{\"entries\":[{\"directory\":\"" + name + "\",\"formats\":88}]}}");
            assertThrows(java.io.IOException.class, () -> ResourceIndex.build(sources(root), config(),
                    ignored -> new ResourceIndex.PackFormat(88,0)), name);
        }
    }

    @Test void versionedAndUppercaseOverlayNamesWorkInDirectoriesAndArchives() throws Exception {
        Map<String,String> files = new LinkedHashMap<>();
        files.put("pack.mcmeta", """
                {"overlays":{"entries":[
                  {"directory":"1.21.5","formats":[55,100]},
                  {"directory":"New_26.2-RC","formats":[88,100]}]}}
                """);
        files.put(ASSET, "base");
        files.put("1.21.5/" + ASSET, "versioned");
        files.put("New_26.2-RC/" + ASSET, "uppercase");
        Path directory = root.resolve("versioned");
        Path archive = root.resolve("versioned.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            for (var file : files.entrySet()) {
                Path target = directory.resolve(file.getKey());
                Files.createDirectories(target.getParent());
                Files.writeString(target, file.getValue());
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        for (Path source : List.of(directory, archive)) {
            for (var sample : Map.of(54, "base", 55, "versioned", 88, "uppercase").entrySet()) {
                try (ResourceIndex index = ResourceIndex.build(sources(source), config(),
                        ignored -> new ResourceIndex.PackFormat(sample.getKey(),0))) {
                    assertEquals(sample.getValue(), index.find(ASSET).orElseThrow().readUtf8());
                }
            }
        }
    }

    @Test void directoryAssetsRemainBoundedByTheirIndexedSize() throws Exception {
        Path asset = root.resolve(ASSET);
        Files.createDirectories(asset.getParent());
        Files.writeString(asset, "old");
        try (ResourceIndex index = ResourceIndex.build(sources(root), config())) {
            var entry = index.find(ASSET).orElseThrow();
            assertEquals("old", entry.readUtf8());
            Files.writeString(asset, "replacement");
            assertThrows(java.io.IOException.class, entry::readBytes);
        }
    }

    /** Some pack packers write one name twice; the pack still loads and the entry the archive resolves wins. */
    @Test void archivesWithARepeatedEntryNameStillIndex() throws Exception {
        Path archive = root.resolve("repeated.zip");
        String twin = ASSET.replace("test.json", "tesX.json");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            for (String[] entry : new String[][]{{"pack.mcmeta", METADATA}, {ASSET, "one"}, {twin, "two"}}) {
                zip.putNextEntry(new ZipEntry(entry[0]));
                zip.write(entry[1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        byte[] bytes = Files.readAllBytes(archive);
        byte[] from = "tesX.json".getBytes(StandardCharsets.US_ASCII), to = "test.json".getBytes(StandardCharsets.US_ASCII);
        for (int i = 0; i + from.length <= bytes.length; i++) {
            if (Arrays.equals(bytes, i, i + from.length, from, 0, from.length)) System.arraycopy(to, 0, bytes, i, to.length);
        }
        Files.write(archive, bytes);
        String expected;
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            assertEquals(2, Collections.list(zip.entries()).stream().filter(entry -> entry.getName().equals(ASSET)).count());
            expected = new String(zip.getInputStream(zip.getEntry(ASSET)).readAllBytes(), StandardCharsets.UTF_8);
        }
        try (ResourceIndex index = ResourceIndex.build(sources(archive), config(), ignored -> new ResourceIndex.PackFormat(88,1))) {
            assertEquals(expected, index.find(ASSET).orElseThrow().readUtf8());
        }
    }

    @Test void modelDirectoryUsesTheConfiguredAggregateLimit() throws Exception {
        Files.writeString(root.resolve("first.bbmodel"), "12345");
        Files.writeString(root.resolve("second.bbmodel"), "12345");
        var sources = List.of(new ContentSource("bettermodel", ContentSource.Kind.MODEL_SOURCE, root, 0));
        var limited = new TwilightConfig(false, false, false, false, 40, 100, 9, 1000,
                false, true, List.of(), "auto", false, false, 3);
        assertThrows(java.io.IOException.class, () -> ResourceIndex.build(sources, limited));
    }

    @Test void modernSingleElementAndDottedGeneratorVersionsKeepMinorPrecision() throws Exception {
        Path pack = root.resolve("modern");
        Files.createDirectories(pack);
        Files.writeString(pack.resolve("pack.mcmeta"), """
                {"overlays":{"entries":[
                  {"directory":"all75","min_format":[75],"max_format":[75]},
                  {"directory":"minor","min_format":97.1,"max_format":"97.10"},
                  {"directory":"exact","min_format":[97,10],"max_format":[97,10]}]}}
                """);
        for (String prefix : List.of("", "all75/", "minor/", "exact/")) {
            Path file = pack.resolve(prefix + ASSET);
            Files.createDirectories(file.getParent());
            Files.writeString(file, prefix.isEmpty() ? "base" : prefix);
        }
        for (var sample : Map.of(new ResourceIndex.PackFormat(75,9), "all75/",
                new ResourceIndex.PackFormat(97,0), "base", new ResourceIndex.PackFormat(97,1), "minor/",
                new ResourceIndex.PackFormat(97,10), "exact/", new ResourceIndex.PackFormat(97,11), "base").entrySet()) {
            try (ResourceIndex index = ResourceIndex.build(sources(pack), config(), ignored -> sample.getKey())) {
                assertEquals(sample.getValue(), index.find(ASSET).orElseThrow().readUtf8());
            }
        }
    }

    @Test void usesDataAndResourceVersionsSeparatelyForBothServerGenerations() throws Exception {
        Path rp = root.resolve("resource"), dp = root.resolve("datapack");
        String data = "data/demo/function/test.mcfunction";
        for (Path pack : List.of(rp, dp)) {
            Files.createDirectories(pack);
            Files.writeString(pack.resolve("pack.mcmeta"), """
                    {"overlays":{"entries":[
                      {"directory":"old_rp","min_format":[75,0],"max_format":[75,0]},
                      {"directory":"old_dp","min_format":[94,1],"max_format":[94,1]},
                      {"directory":"new_rp","min_format":[97,1],"max_format":[97,1]},
                      {"directory":"new_dp","min_format":[121,0],"max_format":[121,0]}]}}
                    """);
            for (String prefix : List.of("old_rp", "old_dp", "new_rp", "new_dp")) {
                Path file = pack.resolve(prefix + "/" + (pack.equals(rp) ? ASSET : data));
                Files.createDirectories(file.getParent());
                Files.writeString(file, prefix);
            }
        }
        var sources = List.of(new ContentSource("rp", ContentSource.Kind.RESOURCE_PACK, rp, 1),
                new ContentSource("dp", ContentSource.Kind.DATAPACK, dp, 2));
        for (boolean modern : List.of(false, true)) {
            try (ResourceIndex index = ResourceIndex.build(sources, config(), kind ->
                    kind == ContentSource.Kind.DATAPACK ? new ResourceIndex.PackFormat(modern ? 121 : 94, modern ? 0 : 1)
                            : new ResourceIndex.PackFormat(modern ? 97 : 75, modern ? 1 : 0))) {
                assertEquals(modern ? "new_rp" : "old_rp", index.find(ASSET).orElseThrow().readUtf8());
                assertEquals(modern ? "new_dp" : "old_dp", index.find(data).orElseThrow().readUtf8());
            }
        }
    }

    @Test void conversionIsolatesInvalidMetadataAndIdentifiesArchiveEntryAndValue() throws Exception {
        Path bad = root.resolve("bad.zip"), good = root.resolve("good");
        Files.createDirectories(good.resolve("assets/demo/models"));
        Files.writeString(good.resolve(ASSET), "good");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(bad))) {
            for (var file : Map.of("pack.mcmeta", """
                    {"overlays":{"entries":[{"directory":"invalid","min_format":[75,-1],"max_format":97}]}}
                    """, ASSET, "must not leak", "invalid/" + ASSET, "must not leak either").entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        var sources = List.of(new ContentSource("good", ContentSource.Kind.RESOURCE_PACK, good, 1),
                new ContentSource("bad", ContentSource.Kind.RESOURCE_PACK, bad, 2));
        try (ResourceIndex index = ResourceIndex.buildForConversion(sources, config(), ignored -> new ResourceIndex.PackFormat(75,0))) {
            assertEquals("good", index.find(ASSET).orElseThrow().readUtf8());
            assertEquals(1, index.findAll(ASSET).size());
            assertEquals(1, index.sourceProblems().size());
            String problem = index.sourceProblems().getFirst();
            assertTrue(problem.contains("bad.zip!/pack.mcmeta"), problem);
            assertTrue(problem.contains("overlays.entries[0]"), problem);
            assertTrue(problem.contains("min_format[1]: -1"), problem);
        }
        assertThrows(java.io.IOException.class, () -> ResourceIndex.build(sources, config(), ignored -> new ResourceIndex.PackFormat(75,0)));
    }

    @Test void conversionDoesNotHideVanillaLookupFailure() throws Exception {
        Files.writeString(root.resolve("pack.mcmeta"), METADATA);
        var error = assertThrows(java.io.IOException.class, () -> ResourceIndex.buildForConversion(sources(root), config(),
                ignored -> { throw new java.io.IOException("vanilla unavailable"); }));
        assertEquals("vanilla unavailable", error.getMessage());
    }

    @Test void malformedModernRangeDoesNotFallBackToLegacyFormats() throws Exception {
        Files.writeString(root.resolve("pack.mcmeta"), """
                {"overlays":{"entries":[{"directory":"bad","formats":75,"min_format":[75]}]}}
                """);
        var error = assertThrows(java.io.IOException.class, () -> ResourceIndex.build(sources(root), config(),
                ignored -> new ResourceIndex.PackFormat(75,0)));
        assertTrue(error.getMessage().contains("max_format"), error.getMessage());
    }

    private static Map<String,String> entries() {
        Map<String,String> entries = new LinkedHashMap<>();
        entries.put("pack.mcmeta", METADATA);
        entries.put(ASSET,"base");
        entries.put("old/"+ASSET,"old");
        entries.put("z_first/"+ASSET,"first");
        entries.put("a_last/"+ASSET,"last");
        entries.put("future/"+ASSET,"future");
        entries.put("old/assets/demo/models/old-only.json","old-only");
        entries.put("future/assets/demo/models/future-only.json","future-only");
        entries.put("unused/assets/demo/models/undeclared.json","unreferenced");
        return entries;
    }

    private static List<ContentSource> sources(Path path) {
        return List.of(new ContentSource("test",ContentSource.Kind.RESOURCE_PACK,path,1));
    }
    private static TwilightConfig config() {
        return new TwilightConfig(false,true,false,false,40,100,10_000_000,1000,
                false,false,List.of(),"auto",false,false,3);
    }
}
