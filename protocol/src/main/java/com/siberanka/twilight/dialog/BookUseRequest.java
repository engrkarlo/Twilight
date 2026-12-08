/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Server-confirmed use of the selected written-book slot, correlated with a Bedrock use transaction. */
public record BookUseRequest(UUID player, int slot, long started) {
    public boolean isRecent(long now) {
        long age = now - started;
        return age >= 0 && age <= TimeUnit.SECONDS.toNanos(1);
    }
}
