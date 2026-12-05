/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.Optional;

/** Bounded, pinned official Bedrock reference assets. No proprietary reference assets are bundled in the plugin. */
final class BedrockReference {
    static final String REVISION = "15701fa9c13923f12662984c32c124327e40e3d3";
    private static final int MAX = 2 * 1024 * 1024;
    private final Path directory;
    private final boolean download;
    private final HttpClient client;
    private boolean unavailable;

    BedrockReference(Path cache, boolean download) {
        this.directory = cache.resolve(REVISION);
        this.download = download;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    Optional<byte[]> read(String path) throws IOException {
        if (!path.matches("[a-zA-Z0-9_./-]+") || path.contains("..") || path.startsWith("/"))
            throw new IOException("Invalid Bedrock reference path");
        Path file = directory.resolve(path);
        if (Files.isRegularFile(file) && Files.size(file) <= MAX)
            return Optional.of(Files.readAllBytes(file));
        if (!download || unavailable) return Optional.empty();
        var uri = URI.create("https://raw.githubusercontent.com/Mojang/bedrock-samples/" + REVISION + "/resource_pack/" + path);
        try {
            var response = client.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                if (response.statusCode() == 404) return Optional.empty();
                if (response.statusCode() != 200) { unavailable = true; return Optional.empty(); }
                byte[] bytes = body.readNBytes(MAX + 1);
                if (bytes.length > MAX || bytes.length == 0) throw new IOException("Bedrock reference exceeds size limit");
                Files.createDirectories(file.getParent());
                Path temporary = Files.createTempFile(file.getParent(), ".reference-", ".tmp");
                try {
                    Files.write(temporary, bytes);
                    Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                } finally { Files.deleteIfExists(temporary); }
                return Optional.of(bytes);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            unavailable = true;
            return Optional.empty();
        } catch (IOException failed) {
            unavailable = true;
            return Optional.empty();
        }
    }
}
