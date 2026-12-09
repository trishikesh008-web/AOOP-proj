package com.slotsnap.shared.outbox;

import com.slotsnap.config.AppProperties;
import com.slotsnap.shared.domain.EventEnvelope;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Delivers one outbox row in its own transaction.
 *
 * <p>Successful delivery commits the listener effects, their idempotency claims and the {@code
 * published_at} marker atomically. A listener failure rolls all of that back in a separate
 * transaction, then records the attempt, applies exponential backoff, and moves the event to the
 * dead-letter table after {@code app.outbox.max-attempts}.
 */
@Service
public class OutboxDeliveryService {

  private static final Logger log = LoggerFactory.getLogger(OutboxDeliveryService.class);

  private final OutboxEventRepository events;
  private final EventDispatcher dispatcher;
  private final JdbcTemplate jdbc;
  private final int maxAttempts;
  private final long baseBackoffMs;
  private final TransactionTemplate requiredTx;
  private final TransactionTemplate requiresNewTx;

  public OutboxDeliveryService(
      OutboxEventRepository events,
      EventDispatcher dispatcher,
      JdbcTemplate jdbc,
      AppProperties properties,
      PlatformTransactionManager transactionManager) {
    this.events = events;
    this.dispatcher = dispatcher;
    this.jdbc = jdbc;
    this.maxAttempts = Math.max(1, properties.outbox().maxAttempts());
    this.baseBackoffMs = Math.max(10, properties.outbox().baseBackoffMs());
    this.requiredTx = new TransactionTemplate(transactionManager);
    this.requiresNewTx = new TransactionTemplate(transactionManager);
    this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  /** Delivers the event, swallowing failures after recording them (at-least-once contract). */
  public void deliver(UUID eventId) {
    try {
      requiredTx.executeWithoutResult(status -> dispatch(eventId));
    } catch (RuntimeException failure) {
      requiresNewTx.executeWithoutResult(status -> recordFailure(eventId, failure));
    }
  }

  private void dispatch(UUID eventId) {
    OutboxEventEntity row = events.findById(eventId).orElse(null);
    if (row == null || row.getPublishedAt() != null) {
      return;
    }
    EventEnvelope envelope =
        new EventEnvelope(
            row.getId(),
            row.getEventType(),
            row.getAggregateType(),
            row.getAggregateId(),
            row.getPayload(),
            row.getOccurredAt());
    dispatcher.dispatch(envelope);
    row.setPublishedAt(Instant.now());
    row.setLastError(null);
    events.save(row);
    log.debug("Delivered outbox event {} ({})", row.getId(), row.getEventType());
  }

  private void recordFailure(UUID eventId, RuntimeException failure) {
    OutboxEventEntity row = events.findById(eventId).orElse(null);
    if (row == null || row.getPublishedAt() != null) {
      return;
    }
    int attempts = row.getAttempts() + 1;
    row.setAttempts(attempts);
    row.setLastError(truncate(describe(failure)));
    if (attempts >= maxAttempts) {
      row.setPublishedAt(Instant.now());
      jdbc.update(
          "insert into outbox_dead_letter (event_id, event_type, payload, attempts, last_error) "
              + "values (?, ?, ?::jsonb, ?, ?)",
          row.getId(),
          row.getEventType(),
          row.getPayload().toString(),
          attempts,
          row.getLastError());
      log.error(
          "Outbox event {} moved to dead letter after {} attempts: {}",
          row.getId(),
          attempts,
          row.getLastError());
    } else {
      long backoff = baseBackoffMs * (1L << Math.min(attempts, 10));
      row.setNextAttemptAt(Instant.now().plusMillis(backoff));
      log.warn(
          "Outbox delivery of {} failed (attempt {}), retrying in {} ms: {}",
          row.getId(),
          attempts,
          backoff,
          row.getLastError());
    }
    events.save(row);
  }

  private static String describe(RuntimeException failure) {
    String message =
        failure.getMessage() == null ? failure.getClass().getName() : failure.getMessage();
    return failure.getClass().getSimpleName() + ": " + message;
  }

  private static String truncate(String value) {
    return value.length() > 1000 ? value.substring(0, 1000) : value;
  }
}
