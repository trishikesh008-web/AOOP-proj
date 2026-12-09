package com.slotsnap.booking.infra;

import com.fasterxml.jackson.databind.JsonNode;
import com.slotsnap.booking.domain.BookingKind;
import com.slotsnap.booking.domain.BookingStatus;
import com.slotsnap.shared.domain.TierCode;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Persistence for bookings of courts, classes and personal-training sessions. */
@Entity
@Table(name = "booking")
@Getter
@Setter
@NoArgsConstructor
public class BookingEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(nullable = false, unique = true)
  private String reference;

  @Column(name = "member_id", nullable = false)
  private UUID memberId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private BookingKind kind;

  @Column(name = "court_id")
  private UUID courtId;

  @Column(name = "class_id")
  private UUID classId;

  @Column(name = "trainer_id")
  private UUID trainerId;

  @Column(name = "slot_start", nullable = false)
  private Instant slotStart;

  @Column(name = "slot_end", nullable = false)
  private Instant slotEnd;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private BookingStatus status;

  @Column(name = "base_amount", nullable = false)
  private BigDecimal baseAmount;

  @Column(nullable = false)
  private String strategy;

  @Column(nullable = false)
  private BigDecimal multiplier;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private TierCode tier;

  @Column(name = "discount_percent", nullable = false)
  private int discountPercent;

  @Column(name = "discount_amount", nullable = false)
  private BigDecimal discountAmount;

  @Column(name = "credit_applied", nullable = false)
  private boolean creditApplied;

  @Column(nullable = false)
  private BigDecimal amount;

  @Column(nullable = false)
  private String currency = "INR";

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "price_breakdown", nullable = false)
  private JsonNode priceBreakdown;

  @Column(name = "idempotency_key")
  private String idempotencyKey;

  @Column(name = "hold_expires_at")
  private Instant holdExpiresAt;

  @Version
  @Column(nullable = false)
  private long version;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt = Instant.now();

  @Column(name = "cancelled_at")
  private Instant cancelledAt;

  @Column(name = "refund_amount")
  private BigDecimal refundAmount;
}
