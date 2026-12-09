package com.slotsnap.shared.outbox;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for outbox rows; the relay uses JDBC for SKIP LOCKED leases. */
public interface OutboxEventRepository extends JpaRepository<OutboxEventEntity, UUID> {}
