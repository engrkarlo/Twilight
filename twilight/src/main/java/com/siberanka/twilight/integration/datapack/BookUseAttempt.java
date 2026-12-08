/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.integration.datapack;

import com.siberanka.twilight.dialog.BookUseRequest;

final class BookUseAttempt {
    private BookUseAttempt() {}

    static boolean shouldRepair(BookUseRequest request, long now, Long denied, Long nativeAward, int count) {
        return request.isRecent(now) && count < Integer.MAX_VALUE
                && (denied == null || denied < request.started())
                && (nativeAward == null || nativeAward < request.started());
    }
}
