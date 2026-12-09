package com.slotsnap.payments.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.RefundId;
import java.time.Instant;
import java.util.UUID;

/** A refund was executed by the gateway. */
public record RefundProcessed(
    UUID eventId,
    Instant occurredAt,
    RefundId refundId,
    BookingId bookingId,
    MemberId memberId,
    Money amount,
    String status)
    implements DomainEvent {

  public static RefundProcessed now(
      RefundId refundId, BookingId bookingId, MemberId memberId, Money amount, String status) {
    return new RefundProcessed(
        UUID.randomUUID(), Instant.now(), refundId, bookingId, memberId, amount, status);
  }

  @Override
  public String eventType() {
    return "refund.processed";
  }
}
