package com.slotsnap.facility.infra;

import com.slotsnap.facility.domain.Sport;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A trainer, optionally linked to a login account. */
@Entity
@Table(name = "trainer")
@Getter
@Setter
@NoArgsConstructor
public class TrainerEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "user_id")
  private UUID userId;

  @Column(name = "display_name", nullable = false)
  private String displayName;

  private String bio;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Sport sport = Sport.TENNIS;

  @Column(name = "hourly_rate", nullable = false)
  private BigDecimal hourlyRate = BigDecimal.ZERO;

  @Column(nullable = false)
  private boolean active = true;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();
}
