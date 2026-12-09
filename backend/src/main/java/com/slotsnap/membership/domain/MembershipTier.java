package com.slotsnap.membership.domain;

import com.slotsnap.shared.domain.TierCode;

/**
 * Sealed membership tier type. Exactly three implementations exist, so every switch over it is
 * exhaustive at compile time (no {@code default} branch anywhere in the codebase).
 */
public sealed interface MembershipTier {

  TierCode code();

  default String displayName() {
    return switch (this) {
      case Basic ignored -> "Basic";
      case Premium ignored -> "Premium";
      case Elite ignored -> "Elite";
    };
  }

  /** Marketing copy used on the membership screen. */
  default String perkSummary() {
    return switch (this) {
      case Basic ignored -> "Book up to 3 days ahead, 5 active bookings";
      case Premium ignored -> "Book 7 days ahead, 10% off, 4 free classes a month";
      case Elite ignored -> "Book 14 days ahead, 20% off, 8 free classes and personal training";
    };
  }

  static MembershipTier from(TierCode code) {
    return switch (code) {
      case BASIC -> new Basic();
      case PREMIUM -> new Premium();
      case ELITE -> new Elite();
    };
  }

  /** Basic membership. */
  record Basic() implements MembershipTier {
    @Override
    public TierCode code() {
      return TierCode.BASIC;
    }
  }

  /** Premium membership. */
  record Premium() implements MembershipTier {
    @Override
    public TierCode code() {
      return TierCode.PREMIUM;
    }
  }

  /** Elite membership. */
  record Elite() implements MembershipTier {
    @Override
    public TierCode code() {
      return TierCode.ELITE;
    }
  }
}
