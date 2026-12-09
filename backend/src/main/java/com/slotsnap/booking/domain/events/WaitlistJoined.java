package com.slotsnap.booking.domain.events;

import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import java.time.Instant;
import java.util.UUID;

/** A member joined a class waitlist at a specific FIFO position. */
public record WaitlistJoined(
    UUID eventId,
    Instant occurredAt,
    ClassId classId,
    MemberId memberId,
    int position,
    String classTitle)
    implements DomainEvent {

  public static WaitlistJoined now(
      ClassId classId, MemberId memberId, int position, String classTitle) {
    return new WaitlistJoined(
        UUID.randomUUID(), Instant.now(), classId, memberId, position, classTitle);
  }

  @Override
  public String eventType() {
    return "waitlist.joined";
  }
}
