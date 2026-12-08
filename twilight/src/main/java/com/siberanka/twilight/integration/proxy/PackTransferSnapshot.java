/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.integration.proxy;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** A single verified, private, disk-backed pack generation for the lifetime of a transfer. */
final class PackTransferSnapshot implements AutoCloseable {
    private final FileChannel file;
    private final long size;

    private PackTransferSnapshot(FileChannel file, long size) {
        this.file = file;
        this.size = size;
    }

    static PackTransferSnapshot open(Path source, long size, byte[] expectedHash) throws IOException {
        if (size <= 0 || Files.size(source) != size) throw new IOException("Pack size changed before transfer");
        Path temporary = Files.createTempFile("twilight-proxy-", ".pack");
        FileChannel target = null;
        try {
            target = FileChannel.open(temporary, StandardOpenOption.READ, StandardOpenOption.WRITE,
                    StandardOpenOption.DELETE_ON_CLOSE);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var input = Files.newInputStream(source)) {
                byte[] bytes = new byte[65_536];
                long remaining = size;
                while (remaining > 0) {
                    int count = input.read(bytes, 0, (int) Math.min(remaining, bytes.length));
                    if (count < 0) throw new IOException("Pack truncated during snapshot");
                    if (count == 0) continue;
                    digest.update(bytes, 0, count);
                    var buffer = ByteBuffer.wrap(bytes, 0, count);
                    while (buffer.hasRemaining()) target.write(buffer);
                    remaining -= count;
                }
                if (input.read() != -1 || !MessageDigest.isEqual(expectedHash, digest.digest()))
                    throw new IOException("Pack changed before transfer");
            }
            return new PackTransferSnapshot(target, size);
        } catch (IOException | NoSuchAlgorithmException | RuntimeException failure) {
            if (target != null) try { target.close(); } catch (IOException close) { failure.addSuppressed(close); }
            else try { Files.deleteIfExists(temporary); } catch (IOException close) { failure.addSuppressed(close); }
            if (failure instanceof IOException io) throw io;
            throw new IOException("Could not snapshot pack", failure);
        }
    }

    byte[] read(long offset, int length) throws IOException {
        if (offset < 0 || length < 0 || offset > size || length > size - offset)
            throw new IOException("Invalid pack chunk range");
        byte[] bytes = new byte[length];
        var buffer = ByteBuffer.wrap(bytes);
        while (buffer.hasRemaining()) {
            if (file.read(buffer, offset + buffer.position()) < 0) throw new IOException("Truncated pack snapshot");
        }
        return bytes;
    }

    @Override public void close() throws IOException { file.close(); }
}
