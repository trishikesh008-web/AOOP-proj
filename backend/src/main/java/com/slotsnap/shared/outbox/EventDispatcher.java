package com.slotsnap.shared.outbox;

import com.slotsnap.shared.domain.EventEnvelope;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Fans an event out to every supporting listener, skipping consumers that already handled it. */
@Component
public class EventDispatcher {

  private static final Logger log = LoggerFactory.getLogger(EventDispatcher.class);

  private final List<DomainEventHandler> handlers;
  private final ProcessedEventStore processedEvents;

  public EventDispatcher(List<DomainEventHandler> handlers, ProcessedEventStore processedEvents) {
    this.handlers =
        handlers.stream().sorted(Comparator.comparing(DomainEventHandler::consumerName)).toList();
    this.processedEvents = processedEvents;
  }

  /** Delivers the event; throws when a listener fails so the relay can retry the whole event. */
  public void dispatch(EventEnvelope event) {
    for (DomainEventHandler handler : handlers) {
      if (!handler.supports(event.eventType())) {
        continue;
      }
      if (!processedEvents.claim(event.eventId(), handler.consumerName())) {
        log.debug(
            "Event {} already handled by {}; skipping", event.eventId(), handler.consumerName());
        continue;
      }
      handler.handle(event);
    }
  }

  public List<String> consumerNames() {
    return handlers.stream().map(DomainEventHandler::consumerName).toList();
  }
}
