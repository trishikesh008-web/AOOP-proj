package com.slotsnap.booking.domain.pricing;

import com.slotsnap.shared.domain.Money;
import java.math.BigDecimal;

/**
 * Strategy pattern: each pricing band knows its own multiplier and how to price a base amount. The
 * active strategy is chosen by {@link PricingPolicy} from admin rules, never by {@code if} chains
 * in services.
 */
public interface PricingStrategy {

  PricingKind kind();

  /** Human-readable strategy name shown in the price breakdown. */
  String displayName();

  /** Multiplier applied to the base court/class price. */
  BigDecimal multiplier();

  /** Applies this strategy to a base price. */
  default Money apply(Money baseAmount) {
    return baseAmount.times(multiplier());
  }
}
