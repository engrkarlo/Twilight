package com.siberanka.twilight.integration.proxy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PackTransferSnapshotTest {
    @TempDir Path root;

    @Test void sourceReplacementCannotChangeAnActiveTransfer() throws Exception {
        Path pack = root.resolve("pack");
        byte[] bytes = {1, 2, 3, 4};
        Files.write(pack, bytes);
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
        try (var snapshot = PackTransferSnapshot.open(pack, bytes.length, hash)) {
            Files.write(pack, new byte[]{5, 6, 7, 8});
            assertArrayEquals(new byte[]{1, 2}, snapshot.read(0, 2));
            assertArrayEquals(new byte[]{3, 4}, snapshot.read(2, 2));
            assertThrows(IOException.class, () -> snapshot.read(3, 2));
            assertThrows(IOException.class, () -> PackTransferSnapshot.open(pack, bytes.length, hash));
        }
    }
}
