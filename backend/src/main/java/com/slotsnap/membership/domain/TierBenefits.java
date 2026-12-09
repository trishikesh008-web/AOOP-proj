package com.slotsnap.membership.domain;

import com.slotsnap.shared.domain.Money;
import java.util.Objects;

/**
 * Editable benefits of one membership tier. Values are stored in {@code tier_benefit} and can be
 * changed by an admin; the domain validates them on the way in and out.
 *
 * @param bookingWindowDays how many days ahead the member may book
 * @param discountPercent discount applied after peak pricing
 * @param monthlyCredits free class credits granted each month
 * @param maxActiveBookings maximum simultaneous active bookings
 * @param allowsPersonalTraining whether personal trainer sessions are permitted
 * @param monthlyPrice monthly subscription price
 */
public record TierBenefits(
    int bookingWindowDays,
    int discountPercent,
    int monthlyCredits,
    int maxActiveBookings,
    boolean allowsPersonalTraining,
    Money monthlyPrice) {

  public TierBenefits {
    Objects.requireNonNull(monthlyPrice, "monthlyPrice");
    if (bookingWindowDays < 1 || bookingWindowDays > 60) {
      throw new IllegalArgumentException("bookingWindowDays must be within 1..60");
    }
    if (discountPercent < 0 || discountPercent > 90) {
      throw new IllegalArgumentException("discountPercent must be within 0..90");
    }
    if (monthlyCredits < 0 || monthlyCredits > 60) {
      throw new IllegalArgumentException("monthlyCredits must be within 0..60");
    }
    if (maxActiveBookings < 1 || maxActiveBookings > 100) {
      throw new IllegalArgumentException("maxActiveBookings must be within 1..100");
    }
  }
}
