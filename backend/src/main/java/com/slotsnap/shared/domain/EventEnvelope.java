package com.slotsnap.shared.domain;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;

/**
 * Transport shape of a {@link DomainEvent} as stored in the outbox and handed to listeners.
 *
 * <p>Listeners get a JSON payload rather than a Java class so that a context can consume another
 * context's events without importing its internals (see the ArchUnit boundary rules).
 */
public record EventEnvelope(
    UUID eventId,
    String eventType,
    String aggregateType,
    UUID aggregateId,
    JsonNode payload,
    Instant occurredAt) {}
