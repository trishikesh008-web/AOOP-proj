package com.slotsnap.payments.infra;

import com.fasterxml.jackson.databind.JsonNode;
import com.slotsnap.payments.domain.PaymentStatus;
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

/** A payment attempt for a booking or membership invoice. */
@Entity
@Table(name = "payment")
@Getter
@Setter
@NoArgsConstructor
public class PaymentEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "booking_id")
  private UUID bookingId;

  @Column(name = "subscription_id")
  private UUID subscriptionId;

  @Column(name = "member_id", nullable = false)
  private UUID memberId;

  @Column(nullable = false)
  private String purpose = "BOOKING";

  @Column(nullable = false)
  private String gateway;

  @Column(name = "order_id", nullable = false)
  private String orderId;

  @Column(name = "gateway_payment_id")
  private String gatewayPaymentId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private PaymentStatus status = PaymentStatus.CREATED;

  @Column(nullable = false)
  private BigDecimal amount;

  @Column(nullable = false)
  private String currency = "INR";

  @Column(name = "idempotency_key")
  private String idempotencyKey;

  private String signature;

  @JdbcTypeCode(SqlTypes.JSON)
  private JsonNode raw;

  @Column(name = "failure_reason")
  private String failureReason;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "captured_at")
  private Instant capturedAt;

  @Version
  @Column(nullable = false)
  private long version;
}
