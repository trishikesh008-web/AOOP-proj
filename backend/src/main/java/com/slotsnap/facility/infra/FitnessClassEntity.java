package com.slotsnap.facility.infra;

import com.slotsnap.facility.domain.ClassStatus;
import com.slotsnap.facility.domain.Sport;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A scheduled class with capacity and seat occupancy. */
@Entity
@Table(name = "fitness_class")
@Getter
@Setter
@NoArgsConstructor
public class FitnessClassEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "facility_id", nullable = false)
  private UUID facilityId;

  @Column(name = "court_id")
  private UUID courtId;

  @Column(name = "trainer_id")
  private UUID trainerId;

  @Column(nullable = false)
  private String title;

  private String description;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Sport sport;

  @Column(name = "starts_at", nullable = false)
  private Instant startsAt;

  @Column(name = "ends_at", nullable = false)
  private Instant endsAt;

  @Column(nullable = false)
  private int capacity;

  @Column(name = "seats_taken", nullable = false)
  private int seatsTaken;

  @Column(name = "base_price", nullable = false)
  private BigDecimal basePrice;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private ClassStatus status = ClassStatus.SCHEDULED;

  @Version
  @Column(nullable = false)
  private long version;
}
