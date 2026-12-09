package com.slotsnap.booking.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import java.time.Instant;
import java.util.UUID;

/** A past confirmed booking was marked completed by the scheduler. */
public record BookingCompleted(
    UUID eventId, Instant occurredAt, BookingId bookingId, MemberId memberId)
    implements DomainEvent {

  public static BookingCompleted now(BookingId bookingId, MemberId memberId) {
    return new BookingCompleted(UUID.randomUUID(), Instant.now(), bookingId, memberId);
  }

  @Override
  public String eventType() {
    return "booking.completed";
  }
}
