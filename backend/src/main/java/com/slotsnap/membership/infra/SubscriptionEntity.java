package com.slotsnap.membership.infra;

import com.slotsnap.membership.domain.SubscriptionStatus;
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

/** Persistence for membership subscriptions. */
@Entity
@Table(name = "subscription")
@Getter
@Setter
@NoArgsConstructor
public class SubscriptionEntity {

  @Id private UUID id = UUID.randomUUID();

  @Column(name = "member_id", nullable = false)
  private UUID memberId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private TierCode tier;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private SubscriptionStatus status;

  @Column(name = "started_at", nullable = false)
  private Instant startedAt;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "price_paid", nullable = false)
  private BigDecimal pricePaid = BigDecimal.ZERO;

  @Column(name = "cancelled_at")
  private Instant cancelledAt;

  @Version
  @Column(nullable = false)
  private long version;
}
