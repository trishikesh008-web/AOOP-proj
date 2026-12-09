package com.slotsnap.membership.infra;

import com.slotsnap.shared.domain.TierCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Persistence for admin-editable tier benefits. */
@Entity
@Table(name = "tier_benefit")
@Getter
@Setter
@NoArgsConstructor
public class TierBenefitEntity {

  @Id
  @Enumerated(EnumType.STRING)
  private TierCode tier;

  @Column(name = "booking_window_days", nullable = false)
  private int bookingWindowDays;

  @Column(name = "discount_percent", nullable = false)
  private int discountPercent;

  @Column(name = "monthly_credits", nullable = false)
  private int monthlyCredits;

  @Column(name = "max_active_bookings", nullable = false)
  private int maxActiveBookings;

  @Column(name = "allows_personal_training", nullable = false)
  private boolean allowsPersonalTraining;

  @Column(name = "monthly_price", nullable = false)
  private BigDecimal monthlyPrice;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt = Instant.now();
}
