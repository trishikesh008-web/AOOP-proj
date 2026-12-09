package com.slotsnap.payments.infra;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Tokenised card/method used for one-tap promotion and reschedule charges (sandbox). */
@Entity
@Table(name = "saved_payment_method")
@Getter
@Setter
@NoArgsConstructor
public class SavedPaymentMethodEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "member_id", nullable = false, unique = true)
  private UUID memberId;

  @Column(nullable = false)
  private String gateway;

  @Column(nullable = false)
  private String token;

  @Column(nullable = false)
  private String brand;

  @Column(nullable = false)
  private String last4;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();
}
