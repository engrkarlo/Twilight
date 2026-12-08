/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

/** Persistent cache identity, independent of the conversion pipeline. */
final class PackIdentity {
    private static final int MAX_PACK_VERSION_COMPONENT = 65_535;
    private PackIdentity() {}

    static String contentDigest(Map<String, byte[]> files) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (var entry : new java.util.TreeMap<>(files).entrySet()) {
                byte[] path = entry.getKey().getBytes(StandardCharsets.UTF_8);
                byte[] bytes = entry.getValue();
                digest.update(java.nio.ByteBuffer.allocate(8).putInt(path.length).putInt(bytes.length).array());
                digest.update(path);
                digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    static JsonObject manifest(Path dataDirectory, Map<String, byte[]> contentWithoutManifest) throws IOException {
        Properties identity = new Properties();
        Path identityFile = dataDirectory.resolve("pack-identity.properties");
        if (Files.isRegularFile(identityFile)) try (InputStream input = Files.newInputStream(identityFile)) { identity.load(input); }
        String header = identity.getProperty("header", UUID.randomUUID().toString());
        String module = identity.getProperty("module", UUID.randomUUID().toString());
        String digest = contentDigest(contentWithoutManifest);
        String oldDigest = identity.getProperty("content-sha256");
        int build;
        try { build = Integer.parseInt(identity.getProperty("version", "0")); }
        catch (NumberFormatException invalid) { build = 0; }
        if (build < 1 || build > MAX_PACK_VERSION_COMPONENT) {
            build = previousVersion(dataDirectory);
            oldDigest = null;
        }
        if (!digest.equals(oldDigest)) {
            if (build == MAX_PACK_VERSION_COMPONENT) {
                header = UUID.randomUUID().toString();
                module = UUID.randomUUID().toString();
                build = 1;
            } else build++;
        }
        identity.setProperty("header", header);
        identity.setProperty("module", module);
        identity.setProperty("content-sha256", digest);
        identity.setProperty("version", Integer.toString(build));
        Files.createDirectories(dataDirectory);
        Path temp = Files.createTempFile(dataDirectory, "pack-identity-", ".tmp");
        try {
            try (var output = Files.newOutputStream(temp)) { identity.store(output, "Stable Twilight Bedrock pack identity"); }
            try { Files.move(temp, identityFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                Files.move(temp, identityFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { Files.deleteIfExists(temp); }

        JsonObject headerJson = new JsonObject();
        headerJson.addProperty("name", "Twilight");
        headerJson.addProperty("description", "Server-generated custom content for Geyser");
        headerJson.addProperty("uuid", header);
        headerJson.add("version", BedrockPackCompiler.intArray(1, 0, build));
        headerJson.add("min_engine_version", BedrockPackCompiler.intArray(1, 21, 0));
        JsonObject moduleJson = new JsonObject();
        moduleJson.addProperty("type", "resources");
        moduleJson.addProperty("uuid", module);
        moduleJson.add("version", BedrockPackCompiler.intArray(1, 0, build));
        JsonObject manifest = new JsonObject();
        manifest.addProperty("format_version", 2);
        manifest.add("header", headerJson);
        JsonArray modules = new JsonArray(); modules.add(moduleJson); manifest.add("modules", modules);
        return manifest;
    }

    private static int previousVersion(Path dataDirectory) {
        Path pack = dataDirectory.resolve("build/current/pack.zip");
        if (Files.isRegularFile(pack)) {
            try (var zip = new java.util.zip.ZipFile(pack.toFile())) {
                var entry = zip.getEntry("manifest.json");
                if (entry != null) try (var reader = new java.io.InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
                    int version = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject()
                            .getAsJsonObject("header").getAsJsonArray("version").get(2).getAsInt();
                    return Math.clamp(version, 0, MAX_PACK_VERSION_COMPONENT);
                }
            } catch (IOException | RuntimeException ignored) { /* no usable previous identity */ }
        }
        return 0;
    }
}
