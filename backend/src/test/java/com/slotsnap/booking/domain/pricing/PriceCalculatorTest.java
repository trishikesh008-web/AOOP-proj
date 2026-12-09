package com.slotsnap.booking.domain.pricing;

import static org.assertj.core.api.Assertions.assertThat;

import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TierCode;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.BigRange;
import net.jqwik.api.constraints.IntRange;

/** Example tests plus property tests for the pricing pipeline invariants. */
class PriceCalculatorTest {

  private static final PricingPolicy DEFAULT = PricingPolicy.defaults();

  @org.junit.jupiter.api.Test
  void weekdayMorningIsPeak() {
    PriceBreakdown quote =
        new PriceCalculator(DEFAULT)
            .price(
                Money.rupees(1000),
                LocalDateTime.of(2026, 12, 9, 7, 0),
                TierCode.BASIC,
                0,
                false,
                false);
    assertThat(quote.strategy()).isEqualTo("Peak");
    assertThat(quote.multiplier()).isEqualByComparingTo("1.5");
    assertThat(quote.afterMultiplier()).isEqualTo(Money.rupees(1500));
    assertThat(quote.finalAmount()).isEqualTo(Money.rupees(1500));
  }

  @org.junit.jupiter.api.Test
  void weekendBeatsOffPeak() {
    PriceBreakdown quote =
        new PriceCalculator(DEFAULT)
            .price(
                Money.rupees(1000),
                LocalDateTime.of(2026, 12, 12, 7, 0),
                TierCode.BASIC,
                0,
                false,
                false);
    assertThat(quote.strategy()).isEqualTo("Weekend");
    assertThat(quote.finalAmount()).isEqualTo(Money.rupees(1300));
  }

  @org.junit.jupiter.api.Test
  void tierDiscountAppliesAfterTheMultiplier() {
    PriceBreakdown quote =
        new PriceCalculator(DEFAULT)
            .price(
                Money.rupees(1000),
                LocalDateTime.of(2026, 12, 9, 12, 0),
                TierCode.ELITE,
                20,
                false,
                false);
    assertThat(quote.afterMultiplier()).isEqualTo(Money.rupees(800));
    assertThat(quote.discountAmount()).isEqualTo(Money.rupees(160));
    assertThat(quote.finalAmount()).isEqualTo(Money.rupees(640));
  }

  @org.junit.jupiter.api.Test
  void creditMakesClassBookingsFree() {
    PriceBreakdown quote =
        new PriceCalculator(DEFAULT)
            .price(
                Money.rupees(750),
                LocalDateTime.of(2026, 12, 9, 10, 0),
                TierCode.PREMIUM,
                10,
                true,
                true);
    assertThat(quote.creditApplied()).isTrue();
    assertThat(quote.finalAmount()).isEqualTo(Money.ZERO);
  }

  @org.junit.jupiter.api.Test
  void creditIsIgnoredForCourtBookings() {
    PriceBreakdown quote =
        new PriceCalculator(DEFAULT)
            .price(
                Money.rupees(750),
                LocalDateTime.of(2026, 12, 9, 10, 0),
                TierCode.PREMIUM,
                10,
                true,
                false);
    assertThat(quote.creditApplied()).isFalse();
    assertThat(quote.finalAmount()).isGreaterThan(Money.ZERO);
  }

  @Property
  void finalAmountNeverExceedsTheMultipliedBase(
      @ForAll @BigRange(min = "0", max = "100000") BigDecimal base,
      @ForAll @BigRange(min = "0.1", max = "5") BigDecimal multiplier,
      @ForAll @IntRange(min = 0, max = 100) int discount) {
    PriceBreakdown quote = price(base, multiplier, discount, false);
    assertThat(quote.finalAmount().amount()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
    assertThat(quote.finalAmount()).isLessThanOrEqualTo(quote.afterMultiplier());
  }

  @Property
  void aLargerDiscountNeverRaisesThePrice(
      @ForAll @BigRange(min = "1", max = "100000") BigDecimal base,
      @ForAll @BigRange(min = "0.1", max = "5") BigDecimal multiplier,
      @ForAll @IntRange(min = 0, max = 100) int lower,
      @ForAll @IntRange(min = 0, max = 100) int higher) {
    int small = Math.min(lower, higher);
    int large = Math.max(lower, higher);
    PriceBreakdown smallQuote = price(base, multiplier, small, false);
    PriceBreakdown largeQuote = price(base, multiplier, large, false);
    assertThat(largeQuote.finalAmount()).isLessThanOrEqualTo(smallQuote.finalAmount());
  }

  @Property
  void creditAlwaysZeroesClassBookings(
      @ForAll @BigRange(min = "0", max = "100000") BigDecimal base,
      @ForAll @IntRange(min = 0, max = 100) int discount) {
    PriceBreakdown quote = price(base, new BigDecimal("1.50"), discount, true);
    assertThat(quote.finalAmount()).isEqualTo(Money.ZERO);
    assertThat(quote.creditApplied()).isTrue();
  }

  @Property
  void amountIsRoundedToPaise(
      @ForAll @BigRange(min = "0.01", max = "10000") BigDecimal base,
      @ForAll @BigRange(min = "0.1", max = "5") BigDecimal multiplier) {
    PriceBreakdown quote = price(base, multiplier, 13, false);
    assertThat(quote.finalAmount().amount().scale()).isEqualTo(2);
  }

  private static PriceBreakdown price(
      BigDecimal base, BigDecimal multiplier, int discount, boolean credit) {
    PricingRule allDay =
        new PricingRule(
            "All day",
            PricingKind.OFFPEAK,
            EnumSet.allOf(DayOfWeek.class),
            null,
            null,
            multiplier,
            0,
            true);
    PriceCalculator calculator = new PriceCalculator(new PricingPolicy(List.of(allDay)));
    return calculator.price(
        Money.of(base),
        LocalDateTime.of(2026, 12, 9, 12, 0),
        TierCode.PREMIUM,
        discount,
        credit,
        credit);
  }
}
