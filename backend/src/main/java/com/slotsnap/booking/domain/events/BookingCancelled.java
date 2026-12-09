package com.slotsnap.booking.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * A booking was cancelled. Carries the refund intent that the payments context executes, keeping
 * booking and payment state in sync without a direct dependency between the two contexts.
 */
public record BookingCancelled(
    UUID eventId,
    Instant occurredAt,
    BookingId bookingId,
    MemberId memberId,
    String kind,
    Money refundAmount,
    String reason,
    Instant slotStart)
    implements DomainEvent {

  public static BookingCancelled now(
      BookingId bookingId,
      MemberId memberId,
      String kind,
      Money refundAmount,
      String reason,
      Instant slotStart) {
    return new BookingCancelled(
        UUID.randomUUID(),
        Instant.now(),
        bookingId,
        memberId,
        kind,
        refundAmount,
        reason,
        slotStart);
  }

  @Override
  public String eventType() {
    return "booking.cancelled";
  }
}
