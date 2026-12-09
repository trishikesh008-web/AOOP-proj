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

/** A window a trainer offers for personal sessions. */
@Entity
@Table(name = "trainer_availability")
@Getter
@Setter
@NoArgsConstructor
public class TrainerAvailabilityEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "trainer_id", nullable = false)
  private UUID trainerId;

  @Column(name = "starts_at", nullable = false)
  private Instant startsAt;

  @Column(name = "ends_at", nullable = false)
  private Instant endsAt;
}
