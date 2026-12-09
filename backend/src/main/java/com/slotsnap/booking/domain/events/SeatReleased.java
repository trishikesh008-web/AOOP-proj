package com.slotsnap.booking.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.DomainEvent;
import java.time.Instant;
import java.util.UUID;

/** A class seat became free; the promotion listener reacts to this event. */
public record SeatReleased(
    UUID eventId,
    Instant occurredAt,
    ClassId classId,
    BookingId releasedBookingId,
    Instant slotStart,
    String reason)
    implements DomainEvent {

  public static SeatReleased now(
      ClassId classId, BookingId bookingId, Instant slotStart, String reason) {
    return new SeatReleased(
        UUID.randomUUID(), Instant.now(), classId, bookingId, slotStart, reason);
  }

  @Override
  public String eventType() {
    return "seat.released";
  }
}
