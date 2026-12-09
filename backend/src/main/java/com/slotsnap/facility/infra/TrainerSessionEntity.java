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

/** A booked personal-training session; protected by an exclusion constraint per trainer. */
@Entity
@Table(name = "trainer_session")
@Getter
@Setter
@NoArgsConstructor
public class TrainerSessionEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "trainer_id", nullable = false)
  private UUID trainerId;

  @Column(name = "booking_id")
  private UUID bookingId;

  @Column(name = "member_id", nullable = false)
  private UUID memberId;

  @Column(name = "starts_at", nullable = false)
  private Instant startsAt;

  @Column(name = "ends_at", nullable = false)
  private Instant endsAt;

  @Column(nullable = false)
  private String status = "BOOKED";
}
