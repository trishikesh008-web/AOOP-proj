package com.slotsnap.membership.domain;

import com.slotsnap.shared.domain.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Pro-rata maths for membership upgrades: the unused part of the current month is credited against
 * the new tier's price. All results are rounded to paise and never negative.
 */
public final class Proration {

  private Proration() {}

  /**
   * Value of the remaining period of the current subscription.
   *
   * @param monthlyPrice price currently paid per period
   * @param periodStart start of the paid period
   * @param periodEnd end of the paid period
   * @param now instant the upgrade happens
   */
  public static Money unusedValue(
      Money monthlyPrice, Instant periodStart, Instant periodEnd, Instant now) {
    Objects.requireNonNull(monthlyPrice, "monthlyPrice");
    Objects.requireNonNull(periodStart, "periodStart");
    Objects.requireNonNull(periodEnd, "periodEnd");
    Objects.requireNonNull(now, "now");
    long totalSeconds = Duration.between(periodStart, periodEnd).getSeconds();
    if (totalSeconds <= 0) {
      return Money.ZERO;
    }
    long remainingSeconds = Math.max(0, Duration.between(now, periodEnd).getSeconds());
    if (remainingSeconds == 0) {
      return Money.ZERO;
    }
    BigDecimal fraction =
        BigDecimal.valueOf(remainingSeconds)
            .divide(BigDecimal.valueOf(totalSeconds), 6, RoundingMode.HALF_UP);
    return monthlyPrice.times(fraction);
  }

  /**
   * Amount to charge when upgrading: the new period price minus the unused value of the current
   * period, floored at zero.
   */
  public static Money upgradeCharge(
      Money currentMonthlyPrice,
      Money newTierMonthlyPrice,
      Instant periodStart,
      Instant periodEnd,
      Instant now) {
    Money credit = unusedValue(currentMonthlyPrice, periodStart, periodEnd, now);
    if (credit.compareTo(newTierMonthlyPrice) >= 0) {
      return Money.ZERO;
    }
    return newTierMonthlyPrice.minus(credit);
  }
}
