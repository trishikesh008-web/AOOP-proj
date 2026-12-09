package com.slotsnap.booking.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import java.time.Instant;
import java.util.UUID;

/** A payment hold elapsed without payment. */
public record BookingExpired(
    UUID eventId,
    Instant occurredAt,
    BookingId bookingId,
    MemberId memberId,
    String kind,
    Instant slotStart)
    implements DomainEvent {

  public static BookingExpired now(
      BookingId bookingId, MemberId memberId, String kind, Instant slotStart) {
    return new BookingExpired(
        UUID.randomUUID(), Instant.now(), bookingId, memberId, kind, slotStart);
  }

  @Override
  public String eventType() {
    return "booking.expired";
  }
}
