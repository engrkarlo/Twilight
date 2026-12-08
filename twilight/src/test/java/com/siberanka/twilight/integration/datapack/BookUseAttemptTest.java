package com.siberanka.twilight.integration.datapack;

import com.siberanka.twilight.dialog.BookUseRequest;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookUseAttemptTest {
    @Test void onlyRepairsRecentUncancelledUseWithoutNativeAward() {
        var request = new BookUseRequest(UUID.randomUUID(), 4, 100);
        assertTrue(BookUseAttempt.shouldRepair(request, 200, null, null, 14));
        assertTrue(BookUseAttempt.shouldRepair(request, 200, 99L, 99L, 14));
        assertFalse(BookUseAttempt.shouldRepair(request, 200, 101L, null, 14));
        assertFalse(BookUseAttempt.shouldRepair(request, 200, null, 101L, 14));
        assertFalse(BookUseAttempt.shouldRepair(request, 99, null, null, 14));
        assertFalse(BookUseAttempt.shouldRepair(request, 101 + TimeUnit.SECONDS.toNanos(1), null, null, 14));
        assertFalse(BookUseAttempt.shouldRepair(request, 200, null, null, Integer.MAX_VALUE));
    }
}
