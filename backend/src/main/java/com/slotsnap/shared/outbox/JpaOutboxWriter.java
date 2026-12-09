package com.slotsnap.shared.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slotsnap.shared.domain.DomainEvent;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serialises a domain event into the outbox inside the caller's transaction.
 *
 * <p>{@link Propagation#MANDATORY} makes it impossible to write an outbox row without a surrounding
 * transaction, which is exactly the atomicity guarantee the outbox pattern needs.
 */
@Service
public class JpaOutboxWriter implements OutboxWriter {

  private final OutboxEventRepository repository;
  private final ObjectMapper objectMapper;

  public JpaOutboxWriter(OutboxEventRepository repository, ObjectMapper objectMapper) {
    this.repository = repository;
    this.objectMapper = objectMapper;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void append(DomainEvent event, String aggregateType, UUID aggregateId) {
    JsonNode payload;
    try {
      payload = objectMapper.readTree(objectMapper.writeValueAsString(event));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("Cannot serialise event " + event.eventType(), e);
    }
    OutboxEventEntity row = new OutboxEventEntity();
    row.setId(event.eventId());
    row.setEventType(event.eventType());
    row.setAggregateType(aggregateType);
    row.setAggregateId(aggregateId);
    row.setPayload(payload);
    row.setOccurredAt(event.occurredAt());
    row.setCreatedAt(Instant.now());
    row.setNextAttemptAt(Instant.now());
    repository.save(row);
  }
}
