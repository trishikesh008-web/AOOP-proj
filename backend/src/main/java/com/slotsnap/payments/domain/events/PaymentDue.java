package com.slotsnap.payments.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import java.time.Instant;
import java.util.UUID;

/** An extra amount is due after a reschedule and could not be charged automatically. */
public record PaymentDue(
    UUID eventId,
    Instant occurredAt,
    BookingId bookingId,
    MemberId memberId,
    Money amount,
    String reason)
    implements DomainEvent {

  public static PaymentDue now(
      BookingId bookingId, MemberId memberId, Money amount, String reason) {
    return new PaymentDue(UUID.randomUUID(), Instant.now(), bookingId, memberId, amount, reason);
  }

  @Override
  public String eventType() {
    return "payment.due";
  }
}
