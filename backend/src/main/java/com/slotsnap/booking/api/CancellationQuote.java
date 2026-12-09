package com.slotsnap.booking.api;

import com.slotsnap.shared.domain.Money;

/** Refund preview shown before the member confirms a cancellation. */
public record CancellationQuote(
    Money refundAmount, int percent, String explanation, boolean cancellable) {}
