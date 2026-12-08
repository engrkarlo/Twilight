package com.siberanka.twilight.deploy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/** Publish a complete Twilight-owned directory, retaining the previous generation for recovery. */
public final class DirectoryPublication {
    private DirectoryPublication() {}

    private static Path previous(Path current) {
        return current.resolveSibling(current.getFileName() + ".previous");
    }

    public static void recover(Path current) throws IOException {
        Path previous = previous(current);
        if (!Files.exists(current) && Files.isDirectory(previous)) Files.move(previous, current);
        Path legacy = current.resolveSibling("previous");
        if (current.getFileName().toString().equals("current") && !Files.exists(current) && Files.isDirectory(legacy)) {
            Files.move(legacy, current);
        }
    }

    public static void publish(Path staging, Path current) throws IOException {
        recover(current);
        if (!Files.isDirectory(staging) || Files.isSymbolicLink(staging)) throw new IOException("Missing staged directory: " + staging);
        Path previous = previous(current);
        deleteTree(previous);
        if (Files.exists(current)) Files.move(current, previous);
        try {
            Files.move(staging, current);
        } catch (IOException failure) {
            try { recover(current); } catch (IOException recovery) { failure.addSuppressed(recovery); }
            throw failure;
        }
    }

    static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
        try (var entries = Files.walk(path)) {
            for (Path entry : entries.sorted(Comparator.reverseOrder()).toList()) {
                if (Files.isSymbolicLink(entry)) throw new IOException("Symbolic publication path rejected: " + entry);
                Files.delete(entry);
            }
        }
    }
}
