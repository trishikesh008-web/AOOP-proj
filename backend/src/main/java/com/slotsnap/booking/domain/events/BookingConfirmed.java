package com.slotsnap.booking.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import java.time.Instant;
import java.util.UUID;

/** A booking is paid/confirmed. */
public record BookingConfirmed(
    UUID eventId,
    Instant occurredAt,
    BookingId bookingId,
    MemberId memberId,
    String kind,
    String reference,
    Money amount,
    Instant slotStart)
    implements DomainEvent {

  public static BookingConfirmed now(
      BookingId bookingId,
      MemberId memberId,
      String kind,
      String reference,
      Money amount,
      Instant slotStart) {
    return new BookingConfirmed(
        UUID.randomUUID(), Instant.now(), bookingId, memberId, kind, reference, amount, slotStart);
  }

  @Override
  public String eventType() {
    return "booking.confirmed";
  }
}
