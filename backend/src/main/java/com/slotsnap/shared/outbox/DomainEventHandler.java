package com.slotsnap.shared.outbox;

import com.slotsnap.shared.domain.EventEnvelope;

/**
 * Observer participant: reacts to domain events relayed from the outbox.
 *
 * <p>Publishers never know about listeners, so adding a listener (notifications, promotion, audit,
 * analytics) requires no change to the code that emits the event.
 */
public interface DomainEventHandler {

  /** Stable consumer name used as the idempotency key in {@code processed_event}. */
  String consumerName();

  boolean supports(String eventType);

  void handle(EventEnvelope event);
}
