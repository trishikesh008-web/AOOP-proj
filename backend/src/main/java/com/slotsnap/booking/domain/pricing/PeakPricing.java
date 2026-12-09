package com.slotsnap.booking.domain.pricing;

import java.math.BigDecimal;
import java.util.Objects;

/** Weekday peak hours (default 06:00-09:00 and 17:00-21:00) at a premium multiplier. */
public final class PeakPricing implements PricingStrategy {

  public static final BigDecimal DEFAULT_MULTIPLIER = new BigDecimal("1.50");

  private final BigDecimal multiplier;

  public PeakPricing() {
    this(DEFAULT_MULTIPLIER);
  }

  public PeakPricing(BigDecimal multiplier) {
    this.multiplier = Objects.requireNonNull(multiplier, "multiplier");
    if (multiplier.signum() <= 0) {
      throw new IllegalArgumentException("Peak multiplier must be positive");
    }
  }

  @Override
  public PricingKind kind() {
    return PricingKind.PEAK;
  }

  @Override
  public String displayName() {
    return "Peak";
  }

  @Override
  public BigDecimal multiplier() {
    return multiplier;
  }
}
