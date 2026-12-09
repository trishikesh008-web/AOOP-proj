package com.slotsnap.booking.domain.pricing;

import java.math.BigDecimal;
import java.util.Objects;

/** Off-peak hours, discounted to fill quiet periods. */
public final class OffPeakPricing implements PricingStrategy {

  public static final BigDecimal DEFAULT_MULTIPLIER = new BigDecimal("0.80");

  private final BigDecimal multiplier;

  public OffPeakPricing() {
    this(DEFAULT_MULTIPLIER);
  }

  public OffPeakPricing(BigDecimal multiplier) {
    this.multiplier = Objects.requireNonNull(multiplier, "multiplier");
    if (multiplier.signum() <= 0) {
      throw new IllegalArgumentException("Off-peak multiplier must be positive");
    }
  }

  @Override
  public PricingKind kind() {
    return PricingKind.OFFPEAK;
  }

  @Override
  public String displayName() {
    return "Off-peak";
  }

  @Override
  public BigDecimal multiplier() {
    return multiplier;
  }
}
