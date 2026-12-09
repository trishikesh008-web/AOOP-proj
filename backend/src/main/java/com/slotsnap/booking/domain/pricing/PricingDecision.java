package com.slotsnap.booking.domain.pricing;

import java.math.BigDecimal;
import java.util.Objects;

/** Result of rule selection: the strategy, the rule that selected it and the multiplier used. */
public record PricingDecision(PricingStrategy strategy, PricingRule rule, BigDecimal multiplier) {

  public PricingDecision {
    Objects.requireNonNull(strategy, "strategy");
    Objects.requireNonNull(rule, "rule");
    Objects.requireNonNull(multiplier, "multiplier");
  }

  public String ruleName() {
    return rule.name();
  }
}
