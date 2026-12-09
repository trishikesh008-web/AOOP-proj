package com.slotsnap.shared.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A fact that happened in the domain. Events are written to the transactional outbox in the same
 * database transaction as the state change that produced them, then relayed at least once.
 */
public interface DomainEvent {

  /** Stable identifier used by consumers for idempotent processing. */
  UUID eventId();

  /** When the fact occurred (UTC). */
  Instant occurredAt();

  /** Dotted event name, e.g. {@code booking.cancelled}. */
  String eventType();
}
