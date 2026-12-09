package com.slotsnap.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Append-only audit trail for administrative and money-moving operations. */
@Service
public class AuditService {

  private final JdbcTemplate jdbc;
  private final ObjectMapper objectMapper;

  public AuditService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
    this.jdbc = jdbc;
    this.objectMapper = objectMapper;
  }

  public void record(
      UUID actorId,
      String actorEmail,
      String action,
      String entityType,
      String entityId,
      Map<String, Object> details) {
    String json;
    try {
      json = objectMapper.writeValueAsString(details == null ? Map.of() : details);
    } catch (Exception e) {
      json = "{}";
    }
    jdbc.update(
        "insert into audit_log (actor_id, actor_email, action, entity_type, entity_id, details) "
            + "values (?, ?, ?, ?, ?, ?::jsonb)",
        actorId,
        actorEmail,
        action,
        entityType,
        entityId,
        json);
  }

  public List<Map<String, Object>> recent(int limit) {
    return jdbc.query(
        "select id, actor_id, actor_email, action, entity_type, entity_id, details, created_at "
            + "from audit_log order by created_at desc limit ?",
        (rs, i) -> {
          Map<String, Object> row = new java.util.LinkedHashMap<>();
          row.put("id", rs.getLong("id"));
          row.put("actorId", rs.getObject("actor_id", UUID.class));
          row.put("actorEmail", rs.getString("actor_email"));
          row.put("action", rs.getString("action"));
          row.put("entityType", rs.getString("entity_type"));
          row.put("entityId", rs.getString("entity_id"));
          row.put("details", rs.getString("details"));
          row.put("createdAt", rs.getTimestamp("created_at").toInstant());
          return row;
        },
        Math.max(1, Math.min(limit, 500)));
  }
}
