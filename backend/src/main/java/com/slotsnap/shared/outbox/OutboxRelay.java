package com.slotsnap.shared.outbox;

import com.slotsnap.config.AppProperties;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scheduled outbox relay.
 *
 * <p>Each poll leases a batch with {@code SELECT ... FOR UPDATE SKIP LOCKED} so several relay
 * instances can run concurrently without handing the same row to two of them. Delivery is
 * at-least-once; consumers are idempotent.
 */
@Component
public class OutboxRelay {

  private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

  private final JdbcTemplate jdbc;
  private final OutboxDeliveryService deliveryService;
  private final int batchSize;
  private final boolean enabled;

  public OutboxRelay(
      JdbcTemplate jdbc,
      OutboxDeliveryService deliveryService,
      AppProperties properties,
      @Value("${app.jobs.enabled:true}") boolean enabled) {
    this.jdbc = jdbc;
    this.deliveryService = deliveryService;
    this.batchSize = Math.max(1, properties.outbox().batchSize());
    this.enabled = enabled;
  }

  /** Polls and delivers pending events. */
  @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
  public void poll() {
    if (!enabled) {
      return;
    }
    List<UUID> leased = leaseBatch();
    if (!leased.isEmpty()) {
      log.debug("Relay leased {} outbox events", leased.size());
    }
    for (UUID id : leased) {
      deliveryService.deliver(id);
    }
  }

  /**
   * Leases up to {@code batchSize} due events for this relay instance and hides them from other
   * instances for a minute. Rows that fail are rescheduled with backoff by the delivery service.
   */
  @Transactional
  public List<UUID> leaseBatch() {
    return jdbc.queryForList(
        "with claimed as ("
            + "  select id from outbox_event"
            + "  where published_at is null and next_attempt_at <= now()"
            + "  order by created_at"
            + "  limit ?"
            + "  for update skip locked"
            + ")"
            + " update outbox_event e set next_attempt_at = now() + interval '60 seconds'"
            + " from claimed c where e.id = c.id"
            + " returning e.id",
        UUID.class,
        batchSize);
  }

  /** Exposed for the admin monitor and for deterministic outbox tests. */
  public void drainNow() {
    List<UUID> leased = leaseBatch();
    for (UUID id : leased) {
      deliveryService.deliver(id);
    }
  }
}
