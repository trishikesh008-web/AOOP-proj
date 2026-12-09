package com.slotsnap.shared.outbox;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read/retry operations behind the admin outbox and dead-letter monitor. */
@Service
public class OutboxAdminService {

  private final JdbcTemplate jdbc;

  public OutboxAdminService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Map<String, Object> summary() {
    Integer pending =
        jdbc.queryForObject(
            "select count(*) from outbox_event where published_at is null", Integer.class);
    Integer deadLetters =
        jdbc.queryForObject(
            "select count(*) from outbox_dead_letter where replayed = false", Integer.class);
    Integer publishedLastHour =
        jdbc.queryForObject(
            "select count(*) from outbox_event where published_at > now() - interval '1 hour'",
            Integer.class);
    return Map.of(
        "pending", pending == null ? 0 : pending,
        "deadLetters", deadLetters == null ? 0 : deadLetters,
        "publishedLastHour", publishedLastHour == null ? 0 : publishedLastHour);
  }

  public List<Map<String, Object>> deadLetters(boolean includeReplayed) {
    return jdbc.query(
        "select id, event_id, event_type, attempts, last_error, failed_at, replayed "
            + "from outbox_dead_letter "
            + (includeReplayed ? "" : "where replayed = false ")
            + "order by failed_at desc limit 200",
        (rs, i) ->
            Map.<String, Object>of(
                "id", rs.getObject("id", java.util.UUID.class),
                "eventId", rs.getObject("event_id", java.util.UUID.class),
                "eventType", rs.getString("event_type"),
                "attempts", rs.getInt("attempts"),
                "lastError", rs.getString("last_error") == null ? "" : rs.getString("last_error"),
                "failedAt", rs.getTimestamp("failed_at").toInstant(),
                "replayed", rs.getBoolean("replayed")));
  }

  public List<Map<String, Object>> pending(int limit) {
    return jdbc.query(
        "select id, event_type, aggregate_type, aggregate_id, attempts, next_attempt_at, created_at "
            + "from outbox_event where published_at is null order by created_at limit ?",
        (rs, i) ->
            Map.<String, Object>of(
                "id", rs.getObject("id", java.util.UUID.class),
                "eventType", rs.getString("event_type"),
                "aggregateType", rs.getString("aggregate_type"),
                "aggregateId", rs.getObject("aggregate_id", java.util.UUID.class),
                "attempts", rs.getInt("attempts"),
                "nextAttemptAt", rs.getTimestamp("next_attempt_at").toInstant(),
                "createdAt", rs.getTimestamp("created_at").toInstant()),
        Math.max(1, Math.min(limit, 200)));
  }

  /** Re-queues a dead-lettered event so the relay delivers it again. */
  @Transactional
  public void retry(UUID deadLetterId) {
    Integer updated =
        jdbc.update(
            "update outbox_event e set published_at = null, attempts = 0, "
                + "next_attempt_at = now(), last_error = null "
                + "from outbox_dead_letter d where d.id = ? and d.event_id = e.id",
            deadLetterId);
    if (updated == null || updated == 0) {
      throw new IllegalArgumentException("Dead letter " + deadLetterId + " not found");
    }
    jdbc.update("update outbox_dead_letter set replayed = true where id = ?", deadLetterId);
  }

  /** Health signal used by the admin dashboard. */
  public Instant oldestPending() {
    return jdbc.queryForObject(
        "select min(created_at) from outbox_event where published_at is null",
        (rs, i) -> {
          var ts = rs.getTimestamp(1);
          return ts == null ? null : ts.toInstant();
        });
  }
}
