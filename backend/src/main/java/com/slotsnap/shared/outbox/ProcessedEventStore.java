package com.slotsnap.shared.outbox;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Idempotency guard for at-least-once delivery: the first claim of (event, consumer) returns true,
 * every later claim returns false. The claim joins the consumer's transaction, so a failed handler
 * rolls its claim back and the event is retried.
 */
@Component
public class ProcessedEventStore {

  private final JdbcTemplate jdbc;

  public ProcessedEventStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public boolean claim(UUID eventId, String consumer) {
    int inserted =
        jdbc.update(
            "insert into processed_event (event_id, consumer) values (?, ?) "
                + "on conflict (event_id, consumer) do nothing",
            eventId,
            consumer);
    return inserted == 1;
  }

  public boolean alreadyProcessed(UUID eventId, String consumer) {
    Integer count =
        jdbc.queryForObject(
            "select count(*) from processed_event where event_id = ? and consumer = ?",
            Integer.class,
            eventId,
            consumer);
    return count != null && count > 0;
  }
}
