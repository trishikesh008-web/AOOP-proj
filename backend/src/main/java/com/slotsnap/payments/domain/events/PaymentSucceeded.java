package com.slotsnap.payments.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.PaymentId;
import java.time.Instant;
import java.util.UUID;

/** A payment was captured successfully. */
public record PaymentSucceeded(
    UUID eventId,
    Instant occurredAt,
    PaymentId paymentId,
    BookingId bookingId,
    MemberId memberId,
    Money amount,
    String reference)
    implements DomainEvent {

  public static PaymentSucceeded now(
      PaymentId paymentId, BookingId bookingId, MemberId memberId, Money amount, String reference) {
    return new PaymentSucceeded(
        UUID.randomUUID(), Instant.now(), paymentId, bookingId, memberId, amount, reference);
  }

  @Override
  public String eventType() {
    return "payment.succeeded";
  }
}
