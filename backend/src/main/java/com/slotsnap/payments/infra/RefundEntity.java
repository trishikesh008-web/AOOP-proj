package com.slotsnap.payments.infra;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Refund executed against a captured payment. */
@Entity
@Table(name = "refund")
@Getter
@Setter
@NoArgsConstructor
public class RefundEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "payment_id", nullable = false)
  private UUID paymentId;

  @Column(name = "booking_id", nullable = false)
  private UUID bookingId;

  @Column(nullable = false)
  private BigDecimal amount;

  @Column(nullable = false)
  private String reason;

  @Column(nullable = false)
  private String status;

  @Column(name = "gateway_refund_id")
  private String gatewayRefundId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "processed_at")
  private Instant processedAt;
}
