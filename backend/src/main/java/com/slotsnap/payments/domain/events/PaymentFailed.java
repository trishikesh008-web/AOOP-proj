package com.slotsnap.payments.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.PaymentId;
import java.time.Instant;
import java.util.UUID;

/** A payment attempt failed. */
public record PaymentFailed(
    UUID eventId,
    Instant occurredAt,
    PaymentId paymentId,
    BookingId bookingId,
    MemberId memberId,
    String reason)
    implements DomainEvent {

  public static PaymentFailed now(
      PaymentId paymentId, BookingId bookingId, MemberId memberId, String reason) {
    return new PaymentFailed(
        UUID.randomUUID(), Instant.now(), paymentId, bookingId, memberId, reason);
  }

  @Override
  public String eventType() {
    return "payment.failed";
  }
}
