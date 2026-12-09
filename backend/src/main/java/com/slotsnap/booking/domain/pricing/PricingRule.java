package com.slotsnap.booking.domain.pricing;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import java.util.Set;

/**
 * An admin-editable rule that selects a pricing band for a local date-time.
 *
 * @param name rule name shown to admins
 * @param kind band this rule applies
 * @param daysOfWeek days the rule is active on
 * @param startTime window start, {@code null} for an all-day rule
 * @param endTime window end (exclusive), {@code null} for an all-day rule
 * @param multiplier price multiplier, e.g. 1.50 for peak
 * @param priority higher wins when several rules match
 * @param active whether the rule participates in selection
 */
public record PricingRule(
    String name,
    PricingKind kind,
    Set<DayOfWeek> daysOfWeek,
    LocalTime startTime,
    LocalTime endTime,
    BigDecimal multiplier,
    int priority,
    boolean active) {

  public PricingRule {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(multiplier, "multiplier");
    daysOfWeek = Set.copyOf(daysOfWeek == null ? Set.of() : daysOfWeek);
    if (daysOfWeek.isEmpty()) {
      throw new IllegalArgumentException("Pricing rule must apply to at least one day");
    }
    if (multiplier.signum() <= 0) {
      throw new IllegalArgumentException("Pricing multiplier must be positive");
    }
    if ((startTime == null) != (endTime == null)) {
      throw new IllegalArgumentException("A pricing window needs both a start and an end time");
    }
    if (startTime != null && !endTime.isAfter(startTime)) {
      throw new IllegalArgumentException("Pricing window end must be after start");
    }
  }

  /** True when this rule applies at the given facility-local date-time. */
  public boolean matches(LocalDateTime localDateTime) {
    if (!active || !daysOfWeek.contains(localDateTime.getDayOfWeek())) {
      return false;
    }
    if (startTime == null || endTime == null) {
      return true;
    }
    LocalTime time = localDateTime.toLocalTime();
    return !time.isBefore(startTime) && time.isBefore(endTime);
  }
}
