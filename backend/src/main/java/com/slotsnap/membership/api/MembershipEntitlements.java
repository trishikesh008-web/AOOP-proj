package com.slotsnap.membership.api;

import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.TierCode;
import java.time.Instant;
import java.util.List;

/** Published interface for membership state used by the booking and notification contexts. */
public interface MembershipEntitlements {

  Entitlement entitlements(MemberId memberId);

  int creditBalance(MemberId memberId);

  /** Consumes one class credit, failing when the balance is zero. */
  void consumeCredit(MemberId memberId, BookingId bookingId);

  /** Returns a credit consumed for a booking that was cancelled. */
  void refundCredit(MemberId memberId, BookingId bookingId);

  List<TierInfo> tiers();

  TierInfo tier(TierCode code);

  /** Snapshot of what a member may currently do. */
  record Entitlement(
      MemberId memberId,
      boolean active,
      TierCode tier,
      int bookingWindowDays,
      int discountPercent,
      int monthlyCredits,
      int maxActiveBookings,
      boolean allowsPersonalTraining,
      int creditBalance,
      Instant expiresAt) {}
}
