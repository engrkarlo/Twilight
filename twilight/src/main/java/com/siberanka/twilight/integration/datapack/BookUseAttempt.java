/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.integration.datapack;

import java.util.concurrent.TimeUnit;

/** A recent permitted interaction, not a client-supplied statistic or command. */
record BookUseAttempt(long started, int before, boolean nativeAttempt) {
    // shortcut: coalesce repeated unconfirmed interactions for one player in a one-second window.
    // Upgrade to sequence correlation if traces demonstrate lost legitimate independent uses.
    boolean matches(long confirmed) {
        long elapsed = confirmed - started;
        return elapsed >= 0 && elapsed <= TimeUnit.SECONDS.toNanos(1);
    }

    boolean shouldRepair(long confirmed, int current) {
        return matches(confirmed) && !nativeAttempt && current == before && current < Integer.MAX_VALUE;
    }

    BookUseAttempt observedNativeAward() {
        return new BookUseAttempt(started, before, true);
    }
}
