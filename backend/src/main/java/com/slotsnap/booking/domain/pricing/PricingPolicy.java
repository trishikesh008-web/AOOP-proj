package com.slotsnap.booking.domain.pricing;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

/**
 * Chooses the {@link PricingStrategy} for a local date-time using the highest-priority matching
 * admin rule. The policy is immutable; editing rules in the admin screen rebuilds it.
 */
public final class PricingPolicy {

  private final List<PricingRule> rules;

  public PricingPolicy(List<PricingRule> rules) {
    Objects.requireNonNull(rules, "rules");
    this.rules =
        rules.stream().sorted(Comparator.comparingInt(PricingRule::priority).reversed()).toList();
  }

  /** Default policy: weekend 1.3x, weekday peak 1.5x, everything else 0.8x. */
  public static PricingPolicy defaults(
      BigDecimal peakMultiplier, BigDecimal offPeakMultiplier, BigDecimal weekendMultiplier) {
    SetWeekdays weekdays = new SetWeekdays();
    return new PricingPolicy(
        List.of(
            new PricingRule(
                "Weekend",
                PricingKind.WEEKEND,
                EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
                null,
                null,
                weekendMultiplier,
                100,
                true),
            new PricingRule(
                "Weekday morning peak",
                PricingKind.PEAK,
                weekdays.value(),
                LocalTime.of(6, 0),
                LocalTime.of(9, 0),
                peakMultiplier,
                90,
                true),
            new PricingRule(
                "Weekday evening peak",
                PricingKind.PEAK,
                weekdays.value(),
                LocalTime.of(17, 0),
                LocalTime.of(21, 0),
                peakMultiplier,
                90,
                true),
            new PricingRule(
                "Off-peak",
                PricingKind.OFFPEAK,
                EnumSet.allOf(DayOfWeek.class),
                null,
                null,
                offPeakMultiplier,
                0,
                true)));
  }

  public static PricingPolicy defaults() {
    return defaults(new BigDecimal("1.50"), new BigDecimal("0.80"), new BigDecimal("1.30"));
  }

  /** Selects the pricing band for a facility-local date-time. */
  public PricingDecision select(LocalDateTime localDateTime) {
    Objects.requireNonNull(localDateTime, "localDateTime");
    PricingRule rule =
        rules.stream()
            .filter(r -> r.matches(localDateTime))
            .findFirst()
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "No pricing rule matches "
                            + localDateTime
                            + "; add an off-peak fallback rule"));
    PricingStrategy strategy = strategyFor(rule.kind(), rule.multiplier());
    return new PricingDecision(strategy, rule, rule.multiplier());
  }

  private static PricingStrategy strategyFor(PricingKind kind, BigDecimal multiplier) {
    return switch (kind) {
      case PEAK -> new PeakPricing(multiplier);
      case OFFPEAK -> new OffPeakPricing(multiplier);
      case WEEKEND -> new WeekendPricing(multiplier);
    };
  }

  public List<PricingRule> rules() {
    return rules;
  }

  /** Helper to build the Mon-Fri set without a static initializer block. */
  private record SetWeekdays(EnumSet<DayOfWeek> value) {
    SetWeekdays() {
      this(
          EnumSet.of(
              DayOfWeek.MONDAY,
              DayOfWeek.TUESDAY,
              DayOfWeek.WEDNESDAY,
              DayOfWeek.THURSDAY,
              DayOfWeek.FRIDAY));
    }
  }
}
