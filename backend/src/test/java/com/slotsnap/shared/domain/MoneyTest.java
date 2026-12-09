package com.slotsnap.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

  @Test
  void roundsToPaise() {
    assertThat(Money.of(new BigDecimal("10.005")).amount()).isEqualTo(new BigDecimal("10.01"));
  }

  @Test
  void percentOfRoundsHalfUp() {
    assertThat(Money.rupees("99.99").percentOf(10)).isEqualTo(Money.rupees("10.00"));
    assertThat(Money.rupees(1).percentOf(50)).isEqualTo(Money.rupees("0.50"));
  }

  @Test
  void multiplicationRoundsToPaise() {
    assertThat(Money.rupees(1000).times(new BigDecimal("1.5"))).isEqualTo(Money.rupees(1500));
    assertThat(Money.rupees("333.33").times(new BigDecimal("0.8")))
        .isEqualTo(Money.rupees("266.66"));
  }

  @Test
  void rejectsNegativeAmountsAndFactors() {
    assertThatThrownBy(() -> Money.rupees(-1)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Money.rupees(1).times(new BigDecimal("-1")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void minAndComparisonWork() {
    assertThat(Money.rupees(100).min(Money.rupees(50))).isEqualTo(Money.rupees(50));
    assertThat(Money.rupees(100).compareTo(Money.rupees(50))).isPositive();
  }
}
