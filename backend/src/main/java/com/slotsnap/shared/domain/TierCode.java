package com.slotsnap.shared.domain;

/**
 * Shared vocabulary for membership tiers. The tier behaviour (sealed {@code MembershipTier}) and
 * benefit values live in the membership context; this code is the published identifier used by
 * booking, payments and the API.
 */
public enum TierCode {
  BASIC,
  PREMIUM,
  ELITE
}
