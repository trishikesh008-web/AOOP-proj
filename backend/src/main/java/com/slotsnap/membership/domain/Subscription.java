package com.slotsnap.membership.domain;

import com.slotsnap.shared.domain.Contracts;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.SubscriptionId;
import com.slotsnap.shared.domain.TierCode;
import java.time.Instant;
import java.util.Objects;

/**
 * A member's membership subscription. Transitions (cancel, expire) are explicit and guarded so an
 * ended subscription can never become active again.
 */
public record Subscription(
    SubscriptionId id,
    MemberId memberId,
    TierCode tier,
    SubscriptionStatus status,
    Instant startedAt,
    Instant expiresAt,
    Money pricePaid,
    Instant cancelledAt) {

  public Subscription {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(memberId, "memberId");
    Objects.requireNonNull(tier, "tier");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(startedAt, "startedAt");
    Objects.requireNonNull(expiresAt, "expiresAt");
    Objects.requireNonNull(pricePaid, "pricePaid");
    if (!expiresAt.isAfter(startedAt)) {
      throw new IllegalArgumentException("Subscription must expire after it starts");
    }
  }

  public static Subscription start(
      SubscriptionId id,
      MemberId memberId,
      TierCode tier,
      Instant now,
      Instant expiresAt,
      Money price) {
    return new Subscription(
        id, memberId, tier, SubscriptionStatus.ACTIVE, now, expiresAt, price, null);
  }

  public boolean isActiveAt(Instant instant) {
    return status == SubscriptionStatus.ACTIVE && instant.isBefore(expiresAt);
  }

  public boolean isDueForExpiry(Instant now) {
    return status == SubscriptionStatus.ACTIVE && !now.isBefore(expiresAt);
  }

  /** Cancels the subscription. Cancellation is final. */
  public Subscription cancel(Instant now) {
    Contracts.require(
        status == SubscriptionStatus.ACTIVE,
        "SUBSCRIPTION_NOT_ACTIVE",
        "Only an active subscription can be cancelled (current status: " + status + ")");
    return new Subscription(
        id, memberId, tier, SubscriptionStatus.CANCELLED, startedAt, expiresAt, pricePaid, now);
  }

  /** Marks an elapsed subscription as expired. */
  public Subscription expire(Instant now) {
    Contracts.require(
        isDueForExpiry(now),
        "SUBSCRIPTION_NOT_DUE",
        "Subscription " + id + " is not due for expiry at " + now);
    return new Subscription(
        id,
        memberId,
        tier,
        SubscriptionStatus.EXPIRED,
        startedAt,
        expiresAt,
        pricePaid,
        cancelledAt);
  }

  /** Changes the tier immediately (used by upgrades); the period is preserved. */
  public Subscription changeTier(TierCode newTier, Money newPricePaid) {
    Objects.requireNonNull(newTier, "newTier");
    Contracts.require(
        status == SubscriptionStatus.ACTIVE,
        "SUBSCRIPTION_NOT_ACTIVE",
        "Cannot change tier of a " + status + " subscription");
    return new Subscription(
        id, memberId, newTier, SubscriptionStatus.ACTIVE, startedAt, expiresAt, newPricePaid, null);
  }
}
