package com.slotsnap.notification.infra;

import com.fasterxml.jackson.databind.JsonNode;
import com.slotsnap.notification.domain.NotificationTemplate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A delivered (or attempted) notification on one channel. */
@Entity
@Table(name = "notification")
@Getter
@Setter
@NoArgsConstructor
public class NotificationEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Column(nullable = false)
  private String channel;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private NotificationTemplate template;

  @Column(nullable = false)
  private String subject;

  @Column(nullable = false)
  private String body;

  @Column(nullable = false)
  private String status = "PENDING";

  @JdbcTypeCode(SqlTypes.JSON)
  private JsonNode payload;

  @Column(name = "dedupe_key")
  private String dedupeKey;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "read_at")
  private Instant readAt;
}
