package com.siberanka.twilight.integration.datapack;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookUseAttemptTest {
    @Test void repairsOnlyConfirmedMissingNativeAward() {
        var attempt = new BookUseAttempt(100, 14, false);
        assertTrue(attempt.shouldRepair(200, 14));
        assertFalse(attempt.shouldRepair(200, 15));
        assertFalse(attempt.shouldRepair(200, 13));
        assertFalse(attempt.observedNativeAward().shouldRepair(200, 14));
    }

    @Test void rejectsStaleUnmatchedAndOverflowingAttempts() {
        var attempt = new BookUseAttempt(100, 14, false);
        assertFalse(attempt.shouldRepair(99, 14));
        assertFalse(attempt.shouldRepair(101 + TimeUnit.SECONDS.toNanos(1), 14));
        assertFalse(new BookUseAttempt(100, Integer.MAX_VALUE, false).shouldRepair(200, Integer.MAX_VALUE));
    }
}
