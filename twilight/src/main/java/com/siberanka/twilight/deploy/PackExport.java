/*
 * Copyright (c) 2026 siberanka.
 * Licensed under the Twilight License (PolyForm Noncommercial 1.0.0 with additional terms); see LICENSE.
 */
package com.siberanka.twilight.deploy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Every successful build is also written to {@code plugins/Twilight/export}: the Bedrock pack as
 * {@code Twilight.mcpack} and Geyser's item mappings. Servers whose Geyser runs on a proxy, or that
 * send the pack with another plugin ({@code geyser.send-pack-to-bedrock: false}), take them from there.
 * Files are replaced atomically, so a reader never sees a half-written pack.
 */
public final class PackExport {
    /** The exported pack, relative to Twilight's data folder. */
    public static final String PACK = "export/Twilight.mcpack";

    private PackExport() {}

    public static void write(Path buildOutput, Path dataDirectory) throws IOException {
        Path export = dataDirectory.resolve("export");
        DirectoryPublication.recover(export);
        Path pack = buildOutput.resolve("pack.zip");
        if (!Files.isRegularFile(pack)) throw new IOException("The build has no pack to export: " + pack);
        Files.createDirectories(dataDirectory);
        Path staging = Files.createTempDirectory(dataDirectory, ".export-");
        try {
            Files.copy(pack, staging.resolve("Twilight.mcpack"));
            Path source = buildOutput.resolve("custom_mappings");
            if (Files.isDirectory(source)) {
                Path mappings = Files.createDirectories(staging.resolve("custom_mappings"));
                try (var files = Files.list(source)) {
                    for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                        String name = "twilight_" + file.getFileName().toString().replaceFirst("^geyser_", "");
                        Files.copy(file, mappings.resolve(name));
                    }
                }
            }
            DirectoryPublication.publish(staging, export);
        } finally {
            DirectoryPublication.deleteTree(staging);
        }
    }
}
