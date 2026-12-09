package com.slotsnap.booking.infra;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A confirmed seat in a class; also carries the trainer's attendance mark. */
@Entity
@Table(name = "class_enrollment")
@Getter
@Setter
@NoArgsConstructor
public class EnrollmentEntity {

  public static final String ENROLLED = "ENROLLED";
  public static final String ATTENDED = "ATTENDED";
  public static final String NO_SHOW = "NO_SHOW";
  public static final String CANCELLED = "CANCELLED";

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "class_id", nullable = false)
  private UUID classId;

  @Column(name = "member_id", nullable = false)
  private UUID memberId;

  @Column(name = "booking_id", nullable = false, unique = true)
  private UUID bookingId;

  @Column(nullable = false)
  private String status = ENROLLED;

  @Column(name = "marked_at")
  private Instant markedAt;

  @Column(name = "marked_by")
  private UUID markedBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();
}
