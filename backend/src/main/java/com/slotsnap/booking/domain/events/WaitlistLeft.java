package com.slotsnap.booking.domain.events;

import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import java.time.Instant;
import java.util.UUID;

/** A member left a waitlist; remaining positions were compacted. */
public record WaitlistLeft(
    UUID eventId, Instant occurredAt, ClassId classId, MemberId memberId, int position)
    implements DomainEvent {

  public static WaitlistLeft now(ClassId classId, MemberId memberId, int position) {
    return new WaitlistLeft(UUID.randomUUID(), Instant.now(), classId, memberId, position);
  }

  @Override
  public String eventType() {
    return "waitlist.left";
  }
}
