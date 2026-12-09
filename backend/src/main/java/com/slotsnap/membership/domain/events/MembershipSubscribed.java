package com.slotsnap.membership.domain.events;

import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.SubscriptionId;
import com.slotsnap.shared.domain.TierCode;
import java.time.Instant;
import java.util.UUID;

/** A member started (or switched to) a subscription through purchase. */
public record MembershipSubscribed(
    UUID eventId,
    Instant occurredAt,
    SubscriptionId subscriptionId,
    MemberId memberId,
    TierCode tier,
    Instant expiresAt)
    implements DomainEvent {

  public static MembershipSubscribed now(
      SubscriptionId subscriptionId, MemberId memberId, TierCode tier, Instant expiresAt) {
    return new MembershipSubscribed(
        UUID.randomUUID(), Instant.now(), subscriptionId, memberId, tier, expiresAt);
  }

  @Override
  public String eventType() {
    return "membership.subscribed";
  }
}
