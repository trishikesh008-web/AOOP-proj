package com.slotsnap.booking.domain.pricing;

import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TierCode;
import java.math.BigDecimal;

/**
 * Complete, UI-ready price calculation. It is snapshotted onto the booking, so a later change to
 * pricing rules or tier benefits never alters a booked price.
 *
 * @param baseAmount court/class base price
 * @param strategy pricing band name
 * @param ruleName admin rule that selected the band
 * @param multiplier multiplier applied to the base price
 * @param afterMultiplier base x multiplier
 * @param tier member tier at booking time
 * @param discountPercent tier discount percentage
 * @param discountAmount money removed by the tier discount
 * @param creditApplied true when a class credit covered the remaining amount
 * @param finalAmount amount charged (zero when a credit was used)
 * @param currency ISO currency code
 * @param explanation human readable summary for receipts and tooltips
 */
public record PriceBreakdown(
    Money baseAmount,
    String strategy,
    String ruleName,
    BigDecimal multiplier,
    Money afterMultiplier,
    TierCode tier,
    int discountPercent,
    Money discountAmount,
    boolean creditApplied,
    Money finalAmount,
    String currency,
    String explanation) {}
