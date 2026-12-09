package com.slotsnap.booking.domain;

import com.slotsnap.shared.domain.Money;
import java.time.Duration;
import java.util.Objects;

/**
 * Admin-configurable cancellation refund policy:
 *
 * <ul>
 *   <li>24h or more before the start: 100%
 *   <li>2h to 24h before the start: 50%
 *   <li>less than 2h before the start (or already started): 0%
 * </ul>
 *
 * <p>The quote is shown to the member before they confirm the cancellation.
 */
public record RefundPolicy(
    int fullRefundHours, int halfRefundHours, int fullRefundPercent, int halfRefundPercent) {

  public RefundPolicy {
    if (fullRefundHours <= halfRefundHours || halfRefundHours < 0) {
      throw new IllegalArgumentException("Refund hour thresholds are not ordered");
    }
    if (fullRefundPercent < halfRefundPercent || halfRefundPercent < 0) {
      throw new IllegalArgumentException("Refund percentages are not ordered");
    }
  }

  public static RefundPolicy defaults() {
    return new RefundPolicy(24, 2, 100, 50);
  }

  /** Calculates the refund for a cancellation at a given instant. */
  public RefundQuote quote(Money amountPaid, Duration untilStart) {
    Objects.requireNonNull(amountPaid, "amountPaid");
    Objects.requireNonNull(untilStart, "untilStart");
    long minutes = untilStart.toMinutes();
    int percent;
    String reason;
    if (minutes >= fullRefundHours * 60L) {
      percent = fullRefundPercent;
      reason = "Cancelled " + humanHours(minutes) + " before start, full refund";
    } else if (minutes >= halfRefundHours * 60L) {
      percent = halfRefundPercent;
      reason =
          "Cancelled "
              + humanHours(minutes)
              + " before start, "
              + halfRefundPercent
              + "% refund (between "
              + halfRefundHours
              + "h and "
              + fullRefundHours
              + "h)";
    } else {
      percent = 0;
      reason =
          "Cancelled less than "
              + halfRefundHours
              + "h before start, no refund under the cancellation policy";
    }
    Money refund = amountPaid.percentOf(percent);
    return new RefundQuote(refund, percent, reason);
  }

  private static String humanHours(long minutes) {
    if (minutes >= 120) {
      return (minutes / 60) + "h";
    }
    return minutes + "m";
  }

  /** Refund preview returned to the UI. */
  public record RefundQuote(Money refundAmount, int percent, String explanation) {}
}
