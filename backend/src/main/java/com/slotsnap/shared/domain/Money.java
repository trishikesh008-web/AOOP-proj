package com.slotsnap.shared.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * Immutable money amount in Indian rupees, always rounded to paise (2 decimals).
 *
 * <p>All monetary arithmetic in SlotSnap goes through this type so that rounding is consistent
 * between pricing, payments, refunds and receipts.
 */
public record Money(BigDecimal amount, Currency currency) implements Comparable<Money> {

  public static final Currency INR = Currency.getInstance("INR");
  public static final Money ZERO = new Money(BigDecimal.ZERO, INR);

  public Money {
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(currency, "currency");
    amount = amount.setScale(2, RoundingMode.HALF_UP);
    if (amount.signum() < 0) {
      throw new IllegalArgumentException("Money cannot be negative: " + amount);
    }
  }

  public static Money rupees(String amount) {
    return new Money(new BigDecimal(amount), INR);
  }

  public static Money rupees(long amount) {
    return new Money(BigDecimal.valueOf(amount), INR);
  }

  public static Money of(BigDecimal amount) {
    return new Money(amount, INR);
  }

  public Money plus(Money other) {
    requireSameCurrency(other);
    return new Money(amount.add(other.amount), currency);
  }

  public Money minus(Money other) {
    requireSameCurrency(other);
    return new Money(amount.subtract(other.amount), currency);
  }

  /** Multiplies by an arbitrary factor (peak multipliers, pro-rata fractions). */
  public Money times(BigDecimal factor) {
    Objects.requireNonNull(factor, "factor");
    if (factor.signum() < 0) {
      throw new IllegalArgumentException("Factor cannot be negative: " + factor);
    }
    return new Money(amount.multiply(factor), currency);
  }

  /** Applies a percentage discount, rounding half-up to paise. */
  public Money percentOf(int percent) {
    if (percent < 0 || percent > 100) {
      throw new IllegalArgumentException("Percent must be within 0..100: " + percent);
    }
    return new Money(
        amount
            .multiply(BigDecimal.valueOf(percent))
            .divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP),
        currency);
  }

  public boolean isZero() {
    return amount.signum() == 0;
  }

  public boolean isPositive() {
    return amount.signum() > 0;
  }

  public Money min(Money other) {
    requireSameCurrency(other);
    return amount.compareTo(other.amount) <= 0 ? this : other;
  }

  private void requireSameCurrency(Money other) {
    Objects.requireNonNull(other, "other");
    if (!currency.equals(other.currency)) {
      throw new IllegalArgumentException(
          "Currency mismatch: " + currency + " vs " + other.currency);
    }
  }

  @Override
  public int compareTo(Money other) {
    requireSameCurrency(other);
    return amount.compareTo(other.amount);
  }

  @Override
  public String toString() {
    return currency.getCurrencyCode() + " " + amount.toPlainString();
  }
}
