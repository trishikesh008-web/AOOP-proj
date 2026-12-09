package com.slotsnap.booking.domain.pricing;

import java.math.BigDecimal;
import java.util.Objects;

/** Saturday/Sunday pricing. */
public final class WeekendPricing implements PricingStrategy {

  public static final BigDecimal DEFAULT_MULTIPLIER = new BigDecimal("1.30");

  private final BigDecimal multiplier;

  public WeekendPricing() {
    this(DEFAULT_MULTIPLIER);
  }

  public WeekendPricing(BigDecimal multiplier) {
    this.multiplier = Objects.requireNonNull(multiplier, "multiplier");
    if (multiplier.signum() <= 0) {
      throw new IllegalArgumentException("Weekend multiplier must be positive");
    }
  }

  @Override
  public PricingKind kind() {
    return PricingKind.WEEKEND;
  }

  @Override
  public String displayName() {
    return "Weekend";
  }

  @Override
  public BigDecimal multiplier() {
    return multiplier;
  }
}
