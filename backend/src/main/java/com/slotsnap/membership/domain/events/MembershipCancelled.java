package com.slotsnap.membership.domain.events;

import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.SubscriptionId;
import java.time.Instant;
import java.util.UUID;

/** A member cancelled their subscription. */
public record MembershipCancelled(
    UUID eventId,
    Instant occurredAt,
    SubscriptionId subscriptionId,
    MemberId memberId,
    Instant expiresAt)
    implements DomainEvent {

  public static MembershipCancelled now(
      SubscriptionId subscriptionId, MemberId memberId, Instant expiresAt) {
    return new MembershipCancelled(
        UUID.randomUUID(), Instant.now(), subscriptionId, memberId, expiresAt);
  }

  @Override
  public String eventType() {
    return "membership.cancelled";
  }
}
