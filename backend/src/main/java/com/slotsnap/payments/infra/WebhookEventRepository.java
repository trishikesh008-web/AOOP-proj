package com.slotsnap.payments.infra;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for webhook events. */
public interface WebhookEventRepository extends JpaRepository<WebhookEventEntity, Long> {

  Optional<WebhookEventEntity> findByGatewayAndEventId(String gateway, String eventId);
}
