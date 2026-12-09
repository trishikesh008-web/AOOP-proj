package com.slotsnap.booking.domain.pricing;

import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TierCode;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Applies the pricing pipeline exactly once, in this order:
 *
 * <ol>
 *   <li>base price x strategy multiplier (peak/off-peak/weekend),
 *   <li>membership tier discount on the adjusted price,
 *   <li>free class credit, which covers whatever remains for class bookings.
 * </ol>
 */
public final class PriceCalculator {

  private final PricingPolicy policy;

  public PriceCalculator(PricingPolicy policy) {
    this.policy = Objects.requireNonNull(policy, "policy");
  }

  /**
   * Prices a booking.
   *
   * @param baseAmount court or class base price
   * @param localStart start in the facility's time zone (drives peak/weekend selection)
   * @param tier member's tier code
   * @param discountPercent tier discount percentage from the editable tier benefits
   * @param creditAvailable whether the member has a free class credit
   * @param classBooking true for class bookings, where credits can be applied
   */
  public PriceBreakdown price(
      Money baseAmount,
      LocalDateTime localStart,
      TierCode tier,
      int discountPercent,
      boolean creditAvailable,
      boolean classBooking) {
    Objects.requireNonNull(baseAmount, "baseAmount");
    Objects.requireNonNull(localStart, "localStart");
    Objects.requireNonNull(tier, "tier");
    if (discountPercent < 0 || discountPercent > 100) {
      throw new IllegalArgumentException("discountPercent must be within 0..100");
    }

    PricingDecision decision = policy.select(localStart);
    Money afterMultiplier = decision.strategy().apply(baseAmount);
    Money discount = afterMultiplier.percentOf(discountPercent);
    Money afterDiscount = afterMultiplier.minus(discount);
    boolean applyCredit = classBooking && creditAvailable;
    Money finalAmount = applyCredit ? Money.ZERO : afterDiscount;
    String explanation =
        decision.strategy().displayName()
            + " x"
            + decision.multiplier().stripTrailingZeros().toPlainString()
            + " = "
            + afterMultiplier
            + ", "
            + tier.name()
            + " discount "
            + discountPercent
            + "% (-"
            + discount
            + ")"
            + (applyCredit ? ", 1 class credit applied" : "");
    return new PriceBreakdown(
        baseAmount,
        decision.strategy().displayName(),
        decision.ruleName(),
        decision.multiplier(),
        afterMultiplier,
        tier,
        discountPercent,
        discount,
        applyCredit,
        finalAmount,
        finalAmount.currency().getCurrencyCode(),
        explanation);
  }
}
