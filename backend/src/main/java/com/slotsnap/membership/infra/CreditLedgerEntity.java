package com.slotsnap.membership.infra;

import com.slotsnap.membership.domain.CreditReason;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Immutable credit ledger entry; the latest {@code balanceAfter} is the current balance. */
@Entity
@Table(name = "credit_ledger")
@Getter
@Setter
@NoArgsConstructor
public class CreditLedgerEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "member_id", nullable = false)
  private UUID memberId;

  @Column(nullable = false)
  private int delta;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private CreditReason reason;

  @Column(name = "booking_id")
  private UUID bookingId;

  private String period;

  @Column(name = "balance_after", nullable = false)
  private int balanceAfter;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();
}
