package com.slotsnap.facility.infra;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A window during which a court cannot be booked. */
@Entity
@Table(name = "maintenance_block")
@Getter
@Setter
@NoArgsConstructor
public class MaintenanceBlockEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "court_id", nullable = false)
  private UUID courtId;

  @Column(name = "starts_at", nullable = false)
  private Instant startsAt;

  @Column(name = "ends_at", nullable = false)
  private Instant endsAt;

  @Column(nullable = false)
  private String reason;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();
}
