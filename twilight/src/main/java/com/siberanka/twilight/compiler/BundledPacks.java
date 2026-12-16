/*
 * Copyright (c) 2026 siberanka.
 * Licensed under the Twilight License (PolyForm Noncommercial 1.0.0 with additional terms); see LICENSE.
 */
package com.siberanka.twilight.compiler;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Third-party Bedrock resource pack fragments that are merged into the pack Twilight builds when the matching
 * {@code bundled-packs.*} switch is on. Two kinds exist:
 * <ul>
 *   <li>local: stored unchanged in Twilight's JAR under {@code /bundled-packs/<id>/} with a {@code files.txt} index;</li>
 *   <li>remote: not in the JAR at all. {@code /bundled-packs/<id>/remote.txt} pins a commit, a base URL and the
 *       SHA-256 of every file; the files are downloaded on the server that runs Twilight, checked against those
 *       hashes and cached in the data folder. A failed download or a hash mismatch skips the pack and never fails
 *       the build.</li>
 * </ul>
 * Credits are in {@code THIRD_PARTY_NOTICES.md} and {@code docs/BUNDLED_PACKS.md}.
 *
 * <p>Twilight's own output always wins: a file the build already produced is never replaced, and a UI definition
 * file is merged control by control, keeping Twilight's controls.
 */
public final class BundledPacks {
    private static final String ROOT = "/bundled-packs/";
    private static final com.google.gson.Gson COMPACT = new GsonBuilder().disableHtmlEscaping().create();

    private BundledPacks() {}

    /** A bundled pack and the configuration switch that turns it on. */
    public enum Pack {
        GEYSER_FONT_FIXER("geyser-font-fixer", "GeyserFontFixer Fidelity", "Klisee", "GPL-3.0", true),
        FLAT_GLASS_PANES("flat-glass-panes", "Flat Glass Panes", "Karlo (engrkarlo)", "own work", false),
        NO_RED_SCOREBOARD_NUMBERS("no-red-scoreboard-numbers", "No Red Scoreboard Numbers",
                "DuneSciFye (ofunny/ofunnysBedrockExamples)", "not stated", false);

        private final String id, title, author, license;
        private final boolean remote;

        Pack(String id, String title, String author, String license, boolean remote) {
            this.id = id;
            this.title = title;
            this.author = author;
            this.license = license;
            this.remote = remote;
        }

        /** True when the files are downloaded at runtime and are not part of Twilight's JAR. */
        public boolean remote() { return remote; }

        public String id() { return id; }
        public String title() { return title; }
        public String author() { return author; }
        public String license() { return license; }

        /** The configuration key of this pack's switch. */
        public String configKey() { return "bundled-packs." + id; }

        String resource(String path) { return ROOT + id + "/" + path; }
    }

    /** The packs whose switch {@code enabled} reports on, for a configuration key such as {@code bundled-packs.flat-glass-panes}. */
    public static Set<Pack> selected(Predicate<String> enabled) {
        Set<Pack> packs = EnumSet.noneOf(Pack.class);
        for (Pack pack : Pack.values()) {
            if (enabled.test(pack.configKey())) packs.add(pack);
        }
        return packs;
    }

    /** Fetches one URL, at most {@code maximumBytes}; fails on any status but 200. */
    public interface Fetcher {
        byte[] fetch(String url, int maximumBytes) throws IOException;
    }

    private static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    private static final String REMOTE_HOST = "raw.githubusercontent.com";

    /** Downloads with the JDK's HTTP client, through {@link BoundedDownload}. */
    public static Fetcher httpFetcher() {
        java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                .connectTimeout(java.time.Duration.ofSeconds(10)).build();
        return (url, maximumBytes) -> {
            try {
                var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                        .timeout(java.time.Duration.ofSeconds(20)).header("User-Agent", "Twilight").GET().build();
                var response = BoundedDownload.read(client, request, maximumBytes, java.time.Duration.ofSeconds(30));
                if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
                return response.body();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException("Download interrupted", interrupted);
            }
        };
    }

    /**
     * Adds the files of the given packs to a pack that is being built.
     *
     * @param cacheDirectory where downloaded files of remote packs are kept (one folder per pack and commit)
     * @return one notice per merged pack and per file that was left out, for the build report
     */
    public static List<String> apply(Set<Pack> packs, Map<String, byte[]> packFiles, Path cacheDirectory,
                                     Fetcher fetcher) throws IOException {
        List<String> notices = new ArrayList<>();
        for (Pack pack : Pack.values()) {
            if (!packs.contains(pack)) continue;
            Map<String, byte[]> files = new java.util.LinkedHashMap<>();
            if (pack.remote()) {
                try {
                    files.putAll(download(Remote.parse(new String(readResource(pack.resource("remote.txt")),
                            StandardCharsets.UTF_8)), pack, cacheDirectory, fetcher));
                } catch (IOException failed) {
                    notices.add("Bundled pack " + pack.id() + " was not added: " + failed.getMessage()
                            + ". The pack is built without it; the next build tries again.");
                    continue;
                }
            } else {
                for (String path : index(pack)) files.put(path, read(pack, path));
            }
            int added = 0, merged = 0, kept = 0;
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                String path = file.getKey();
                byte[] bundled = file.getValue();
                byte[] existing = packFiles.get(path);
                if (existing == null) {
                    packFiles.put(path, path.endsWith(".json") ? normalizedJson(bundled, pack, path) : bundled);
                    added++;
                } else if (path.endsWith(".json")) {
                    String problem = mergeJson(existing, bundled, packFiles, path);
                    if (problem == null) merged++;
                    else {
                        kept++;
                        notices.add("Bundled pack " + pack.id() + ": " + path + " " + problem + "; Twilight's file is kept.");
                    }
                } else {
                    kept++;
                    notices.add("Bundled pack " + pack.id() + ": " + path + " already exists in the pack; Twilight's file is kept.");
                }
            }
            notices.add("Bundled pack " + pack.title() + " by " + pack.author() + " (" + pack.license() + ")"
                    + (pack.remote() ? ", downloaded from its author's repository" : "") + ": "
                    + added + " file(s) added, " + merged + " merged" + (kept == 0 ? "" : ", " + kept + " kept as built")
                    + ". See THIRD_PARTY_NOTICES.md.");
        }
        return notices;
    }

    /** A pinned remote pack: where its files are and the SHA-256 each must have. */
    record Remote(String commit, String base, Map<String, String> sha256) {
        static Remote parse(String text) throws IOException {
            String commit = null, base = null;
            Map<String, String> hashes = new java.util.LinkedHashMap<>();
            for (String raw : text.split("\\R")) {
                String line = raw.strip();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("commit=")) commit = line.substring(7);
                else if (line.startsWith("base=")) base = line.substring(5);
                else {
                    String[] parts = line.split("\\s+", 2);
                    if (parts.length != 2 || !parts[0].matches("[0-9a-f]{64}")) throw new IOException("Bad remote entry: " + line);
                    String path = parts[1].strip();
                    if (path.startsWith("/") || path.contains("..") || path.contains("\\") || path.contains("//")
                            || !path.matches("[A-Za-z0-9._/-]+")) {
                        throw new IOException("Unsafe path in remote list: " + path);
                    }
                    hashes.put(path, parts[0]);
                }
            }
            if (commit == null || !commit.matches("[0-9a-f]{40}")) throw new IOException("Remote list has no pinned commit");
            if (base == null || !base.startsWith("https://" + REMOTE_HOST + "/") || !base.endsWith("/") || !base.contains(commit)) {
                throw new IOException("Remote list base must be an https://" + REMOTE_HOST + " URL of the pinned commit");
            }
            if (hashes.isEmpty()) throw new IOException("Remote list has no files");
            return new Remote(commit, base, Map.copyOf(hashes));
        }
    }

    /**
     * Returns the pack-relative files (only {@code font/} and {@code ui/}) of a remote pack, reading each from the cache
     * when its hash matches and downloading it otherwise. Licence and credit files are cached beside them.
     */
    static Map<String, byte[]> download(Remote remote, Pack pack, Path cacheDirectory, Fetcher fetcher) throws IOException {
        Path folder = cacheDirectory.resolve(pack.id()).resolve(remote.commit()).normalize();
        if (!folder.startsWith(cacheDirectory.normalize())) throw new IOException("Unsafe cache folder");
        Map<String, byte[]> files = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, String> entry : new java.util.TreeMap<>(remote.sha256()).entrySet()) {
            String path = entry.getKey(), hash = entry.getValue();
            Path cached = folder.resolve(path).normalize();
            if (!cached.startsWith(folder)) throw new IOException("Unsafe path " + path);
            byte[] bytes = null;
            if (Files.isRegularFile(cached)) {
                try {
                    byte[] stored = Files.readAllBytes(cached);
                    if (hash.equals(sha256(stored))) bytes = stored;
                } catch (IOException unreadable) {
                    // downloaded again below
                }
            }
            if (bytes == null) {
                bytes = fetcher.fetch(remote.base() + path.replace(" ", "%20"), MAX_FILE_BYTES);
                if (!hash.equals(sha256(bytes))) {
                    throw new IOException(path + " does not match its pinned SHA-256 and was discarded");
                }
                Files.createDirectories(cached.getParent());
                Path temporary = cached.resolveSibling(cached.getFileName() + ".part");
                Files.write(temporary, bytes);
                Files.move(temporary, cached, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            if (path.startsWith("font/") || path.startsWith("ui/")) files.put(path, bytes);
        }
        return files;
    }

    private static String sha256(byte[] bytes) throws IOException {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IOException(impossible);
        }
    }

    /** Paths of a pack's files, from its {@code files.txt}. */
    static List<String> index(Pack pack) throws IOException {
        List<String> paths = new ArrayList<>();
        for (String line : new String(readResource(pack.resource("files.txt")), StandardCharsets.UTF_8).split("\\R")) {
            String path = line.strip();
            if (path.isEmpty()) continue;
            if (path.startsWith("/") || path.contains("..") || path.contains("\\")) {
                throw new IOException("Bundled pack " + pack.id() + " lists an unsafe path: " + path);
            }
            paths.add(path);
        }
        return paths;
    }

    static byte[] read(Pack pack, String path) throws IOException {
        return readResource(pack.resource(path));
    }

    private static byte[] readResource(String name) throws IOException {
        try (InputStream input = BundledPacks.class.getResourceAsStream(name)) {
            if (input == null) throw new IOException("Missing bundled resource " + name);
            return input.readAllBytes();
        }
    }

    /** Parses leniently (the sources carry comments and a byte order mark) and writes plain JSON. */
    private static byte[] normalizedJson(byte[] bytes, Pack pack, String path) throws IOException {
        try {
            return COMPACT.toJson(parse(bytes)).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException invalid) {
            throw new IOException("Bundled pack " + pack.id() + " has invalid JSON in " + path, invalid);
        }
    }

    private static JsonElement parse(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') text = text.substring(1);
        return JsonParser.parseString(text);
    }

    /**
     * Adds the controls of {@code bundled} that the existing UI file does not define. Returns null when merged, or the
     * reason the files could not be merged.
     */
    private static String mergeJson(byte[] existing, byte[] bundled, Map<String, byte[]> packFiles, String path) {
        JsonElement current, extra;
        try {
            current = parse(existing);
            extra = parse(bundled);
        } catch (RuntimeException invalid) {
            return "cannot be merged (invalid JSON)";
        }
        if (!current.isJsonObject() || !extra.isJsonObject()) return "cannot be merged (not a JSON object)";
        JsonObject base = current.getAsJsonObject(), addition = extra.getAsJsonObject();
        JsonElement baseNamespace = base.get("namespace"), additionNamespace = addition.get("namespace");
        if (baseNamespace != null && additionNamespace != null && !baseNamespace.equals(additionNamespace)) {
            return "uses another namespace";
        }
        for (Map.Entry<String, JsonElement> entry : addition.entrySet()) {
            if (!base.has(entry.getKey()) && !definesControl(base, entry.getKey())) base.add(entry.getKey(), entry.getValue());
        }
        packFiles.put(path, COMPACT.toJson(base).getBytes(StandardCharsets.UTF_8));
        return null;
    }

    /** Bedrock UI keys look like {@code name@parent}; {@code name} alone already counts as defined. */
    private static boolean definesControl(JsonObject base, String key) {
        String name = key.contains("@") ? key.substring(0, key.indexOf('@')) : key;
        for (String existing : base.keySet()) {
            String existingName = existing.contains("@") ? existing.substring(0, existing.indexOf('@')) : existing;
            if (existingName.equals(name)) return true;
        }
        return false;
    }
}
