package com.slotsnap.booking.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.Money;
import java.time.Instant;

/** Everything the UI needs to render a booking card or detail page. */
public record BookingView(
    BookingId id,
    String reference,
    String kind,
    String status,
    Instant start,
    Instant end,
    String title,
    String facility,
    String trainer,
    Money amount,
    boolean creditApplied,
    JsonNode priceBreakdown,
    Instant holdExpiresAt,
    Instant createdAt,
    Instant cancelledAt,
    Money refundAmount) {}
