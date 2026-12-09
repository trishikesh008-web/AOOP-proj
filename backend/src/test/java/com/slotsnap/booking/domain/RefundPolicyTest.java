package com.slotsnap.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.slotsnap.shared.domain.Money;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class RefundPolicyTest {

  private final RefundPolicy policy = RefundPolicy.defaults();
  private final Money paid = Money.rupees(1000);

  @Test
  void fullRefundAtTwentyFourHoursAndAbove() {
    assertThat(policy.quote(paid, Duration.ofHours(24)).refundAmount())
        .isEqualTo(Money.rupees(1000));
    assertThat(policy.quote(paid, Duration.ofHours(47)).percent()).isEqualTo(100);
  }

  @Test
  void halfRefundFromTwoHoursUpToTwentyFourHours() {
    RefundPolicy.RefundQuote quote = policy.quote(paid, Duration.ofHours(5));
    assertThat(quote.percent()).isEqualTo(50);
    assertThat(quote.refundAmount()).isEqualTo(Money.rupees(500));
    assertThat(policy.quote(paid, Duration.ofMinutes(120)).percent()).isEqualTo(50);
  }

  @Test
  void noRefundBelowTwoHoursOrAfterStart() {
    assertThat(policy.quote(paid, Duration.ofMinutes(119)).refundAmount()).isEqualTo(Money.ZERO);
    assertThat(policy.quote(paid, Duration.ZERO).refundAmount()).isEqualTo(Money.ZERO);
    assertThat(policy.quote(paid, Duration.ofMinutes(-30)).percent()).isZero();
  }

  @Test
  void percentagesRoundToPaise() {
    RefundPolicy custom = new RefundPolicy(24, 2, 33, 11);
    assertThat(custom.quote(Money.rupees("99.99"), Duration.ofHours(30)).refundAmount())
        .isEqualTo(Money.rupees("33.00"));
  }

  @Test
  void rejectsUnorderedThresholds() {
    assertThatThrownBy(() -> new RefundPolicy(2, 24, 100, 50))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new RefundPolicy(24, 2, 50, 100))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
