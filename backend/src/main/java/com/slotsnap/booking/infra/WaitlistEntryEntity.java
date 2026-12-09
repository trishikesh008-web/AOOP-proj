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

/** FIFO waitlist entry for a full class. */
@Entity
@Table(name = "waitlist_entry")
@Getter
@Setter
@NoArgsConstructor
public class WaitlistEntryEntity {

  public static final String WAITING = "WAITING";
  public static final String PROMOTED = "PROMOTED";
  public static final String LEFT = "LEFT";
  public static final String SKIPPED = "SKIPPED";
  public static final String EXPIRED = "EXPIRED";

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "class_id", nullable = false)
  private UUID classId;

  @Column(name = "member_id", nullable = false)
  private UUID memberId;

  private Integer position;

  @Column(name = "original_position", nullable = false)
  private int originalPosition;

  @Column(nullable = false)
  private String status = WAITING;

  @Column(name = "promoted_booking_id")
  private UUID promotedBookingId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "resolved_at")
  private Instant resolvedAt;
}
