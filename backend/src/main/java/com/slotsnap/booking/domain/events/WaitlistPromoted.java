package com.slotsnap.booking.domain.events;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import java.time.Instant;
import java.util.UUID;

/**
 * A waitlisted member was promoted. {@code holdExpiresAt} is null when a free credit confirmed the
 * seat immediately, and set when a payment hold was created instead.
 */
public record WaitlistPromoted(
    UUID eventId,
    Instant occurredAt,
    ClassId classId,
    MemberId memberId,
    BookingId bookingId,
    boolean confirmed,
    Instant holdExpiresAt,
    String classTitle)
    implements DomainEvent {

  public static WaitlistPromoted now(
      ClassId classId,
      MemberId memberId,
      BookingId bookingId,
      boolean confirmed,
      Instant holdExpiresAt,
      String classTitle) {
    return new WaitlistPromoted(
        UUID.randomUUID(),
        Instant.now(),
        classId,
        memberId,
        bookingId,
        confirmed,
        holdExpiresAt,
        classTitle);
  }

  @Override
  public String eventType() {
    return "waitlist.promoted";
  }
}
