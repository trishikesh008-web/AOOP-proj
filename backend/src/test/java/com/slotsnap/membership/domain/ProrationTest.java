package com.slotsnap.membership.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.slotsnap.shared.domain.Money;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ProrationTest {

  private static final Instant START = Instant.parse("2026-12-01T00:00:00Z");
  private static final Instant END = START.plus(Duration.ofDays(30));

  @Test
  void unusedValueIsHalfAfterHalfThePeriod() {
    Instant half = START.plus(Duration.ofDays(15));
    assertThat(Proration.unusedValue(Money.rupees(1200), START, END, half))
        .isEqualTo(Money.rupees(600));
  }

  @Test
  void unusedValueIsZeroWhenPeriodIsOver() {
    assertThat(Proration.unusedValue(Money.rupees(1200), START, END, END.plusSeconds(60)))
        .isEqualTo(Money.ZERO);
  }

  @Test
  void invalidPeriodYieldsZero() {
    assertThat(Proration.unusedValue(Money.rupees(1200), END, START, START)).isEqualTo(Money.ZERO);
  }

  @Test
  void upgradeChargeSubtractsUnusedValue() {
    Instant tenDaysIn = START.plus(Duration.ofDays(10));
    // 2/3 of the month remains: 500 -> 333.33 credit against 2000.
    Money charge =
        Proration.upgradeCharge(Money.rupees(500), Money.rupees(2000), START, END, tenDaysIn);
    assertThat(charge).isEqualTo(Money.rupees("1666.67"));
  }

  @Test
  void upgradeChargeNeverGoesNegative() {
    Instant oneDayIn = START.plus(Duration.ofDays(1));
    Money charge =
        Proration.upgradeCharge(Money.rupees(5000), Money.rupees(100), START, END, oneDayIn);
    assertThat(charge).isEqualTo(Money.ZERO);
  }
}
