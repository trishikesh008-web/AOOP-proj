package com.slotsnap.booking.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * A booking moved to a new slot/class. {@code difference} is positive when an extra charge is due
 * and negative when a refund is owed; the payments listener settles it.
 */
public record BookingRescheduled(
    UUID eventId,
    Instant occurredAt,
    BookingId bookingId,
    MemberId memberId,
    String kind,
    Instant previousStart,
    Instant newStart,
    Money difference,
    String reference)
    implements DomainEvent {

  public static BookingRescheduled now(
      BookingId bookingId,
      MemberId memberId,
      String kind,
      Instant previousStart,
      Instant newStart,
      Money difference,
      String reference) {
    return new BookingRescheduled(
        UUID.randomUUID(),
        Instant.now(),
        bookingId,
        memberId,
        kind,
        previousStart,
        newStart,
        difference,
        reference);
  }

  @Override
  public String eventType() {
    return "booking.rescheduled";
  }
}
