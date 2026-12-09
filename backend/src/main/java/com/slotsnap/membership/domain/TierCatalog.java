package com.slotsnap.membership.domain;

import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TierCode;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * The single source of truth for tier benefit values. The admin screen replaces entries through
 * {@link #with(TierCode, TierBenefits)}; everything else in the domain asks this catalog.
 */
public final class TierCatalog {

  private final Map<TierCode, TierBenefits> benefits;

  public TierCatalog(Map<TierCode, TierBenefits> benefits) {
    Objects.requireNonNull(benefits, "benefits");
    EnumMap<TierCode, TierBenefits> copy = new EnumMap<>(TierCode.class);
    copy.putAll(benefits);
    for (TierCode code : TierCode.values()) {
      if (!copy.containsKey(code)) {
        throw new IllegalArgumentException("Missing benefits for tier " + code);
      }
    }
    this.benefits = Map.copyOf(copy);
  }

  /** Factory defaults: Basic 3d/0%/0 credits, Premium 7d/10%/4, Elite 14d/20%/8. */
  public static TierCatalog defaults() {
    return new TierCatalog(
        Map.of(
            TierCode.BASIC,
            new TierBenefits(3, 0, 0, 5, false, Money.rupees("999.00")),
            TierCode.PREMIUM,
            new TierBenefits(7, 10, 4, 10, false, Money.rupees("1999.00")),
            TierCode.ELITE,
            new TierBenefits(14, 20, 8, 20, true, Money.rupees("3499.00"))));
  }

  public TierBenefits benefitsFor(TierCode code) {
    Objects.requireNonNull(code, "code");
    return benefits.get(code);
  }

  public TierBenefits benefitsFor(MembershipTier tier) {
    return benefitsFor(tier.code());
  }

  /** Returns a new catalog with one tier replaced. */
  public TierCatalog with(TierCode code, TierBenefits newBenefits) {
    EnumMap<TierCode, TierBenefits> copy = new EnumMap<>(benefits);
    copy.put(code, newBenefits);
    return new TierCatalog(copy);
  }

  public Map<TierCode, TierBenefits> all() {
    return benefits;
  }
}
