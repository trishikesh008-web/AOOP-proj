package com.slotsnap.booking.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import java.time.Instant;
import java.util.UUID;

/** A booking was created and is waiting for payment. */
public record BookingRequested(
    UUID eventId,
    Instant occurredAt,
    BookingId bookingId,
    MemberId memberId,
    String kind,
    String reference,
    Money amount,
    Instant holdExpiresAt,
    Instant slotStart)
    implements DomainEvent {

  public static BookingRequested now(
      BookingId bookingId,
      MemberId memberId,
      String kind,
      String reference,
      Money amount,
      Instant holdExpiresAt,
      Instant slotStart) {
    return new BookingRequested(
        UUID.randomUUID(),
        Instant.now(),
        bookingId,
        memberId,
        kind,
        reference,
        amount,
        holdExpiresAt,
        slotStart);
  }

  @Override
  public String eventType() {
    return "booking.requested";
  }
}
