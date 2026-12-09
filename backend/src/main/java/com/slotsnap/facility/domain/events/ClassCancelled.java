package com.slotsnap.facility.domain.events;

import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.DomainEvent;
import java.time.Instant;
import java.util.UUID;

/** A class was cancelled by an admin; booking listeners refund and notify enrolled members. */
public record ClassCancelled(
    UUID eventId, Instant occurredAt, ClassId classId, String title, Instant startsAt)
    implements DomainEvent {

  public static ClassCancelled now(ClassId classId, String title, Instant startsAt) {
    return new ClassCancelled(UUID.randomUUID(), Instant.now(), classId, title, startsAt);
  }

  @Override
  public String eventType() {
    return "class.cancelled";
  }
}
