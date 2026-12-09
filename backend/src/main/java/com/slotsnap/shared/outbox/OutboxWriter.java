package com.slotsnap.shared.outbox;

import com.slotsnap.shared.domain.DomainEvent;
import java.util.UUID;

/**
 * Writes a domain event into the transactional outbox. Implementations must join the caller's
 * database transaction so the event becomes visible if and only if the state change commits.
 */
public interface OutboxWriter {

  void append(DomainEvent event, String aggregateType, UUID aggregateId);
}
