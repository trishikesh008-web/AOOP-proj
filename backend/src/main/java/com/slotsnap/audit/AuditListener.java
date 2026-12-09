package com.slotsnap.audit;

import com.slotsnap.shared.domain.EventEnvelope;
import com.slotsnap.shared.outbox.DomainEventHandler;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Observer listener that appends every booking/payment/membership event to the audit log. It is
 * independent of publishers and idempotent through the outbox consumer key.
 */
@Component
public class AuditListener implements DomainEventHandler {

  private final AuditService audit;

  public AuditListener(AuditService audit) {
    this.audit = audit;
  }

  @Override
  public String consumerName() {
    return "audit";
  }

  @Override
  public boolean supports(String eventType) {
    return eventType.startsWith("booking.")
        || eventType.startsWith("payment.")
        || eventType.startsWith("refund.")
        || eventType.startsWith("membership.")
        || eventType.startsWith("waitlist.")
        || eventType.startsWith("seat.")
        || eventType.startsWith("class.");
  }

  @Override
  public void handle(EventEnvelope event) {
    audit.record(
        null,
        null,
        event.eventType(),
        event.aggregateType(),
        event.aggregateId().toString(),
        Map.of("eventId", event.eventId().toString(), "payload", event.payload()));
  }
}
