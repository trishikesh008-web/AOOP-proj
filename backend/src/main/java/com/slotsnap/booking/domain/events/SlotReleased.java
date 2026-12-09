package com.slotsnap.booking.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.CourtId;
import com.slotsnap.shared.domain.DomainEvent;
import java.time.Instant;
import java.util.UUID;

/** A court slot became free again (cancellation, expiry or reschedule). */
public record SlotReleased(
    UUID eventId,
    Instant occurredAt,
    CourtId courtId,
    BookingId bookingId,
    Instant slotStart,
    Instant slotEnd)
    implements DomainEvent {

  public static SlotReleased now(
      CourtId courtId, BookingId bookingId, Instant slotStart, Instant slotEnd) {
    return new SlotReleased(
        UUID.randomUUID(), Instant.now(), courtId, bookingId, slotStart, slotEnd);
  }

  @Override
  public String eventType() {
    return "slot.released";
  }
}
