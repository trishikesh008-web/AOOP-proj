package com.slotsnap.membership.domain.events;

import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.SubscriptionId;
import java.time.Instant;
import java.util.UUID;

/** Renewal reminder: the subscription expires soon. */
public record MembershipExpiring(
    UUID eventId,
    Instant occurredAt,
    SubscriptionId subscriptionId,
    MemberId memberId,
    Instant expiresAt,
    long daysLeft)
    implements DomainEvent {

  public static MembershipExpiring now(
      SubscriptionId subscriptionId, MemberId memberId, Instant expiresAt, long daysLeft) {
    return new MembershipExpiring(
        UUID.randomUUID(), Instant.now(), subscriptionId, memberId, expiresAt, daysLeft);
  }

  @Override
  public String eventType() {
    return "membership.expiring";
  }
}
