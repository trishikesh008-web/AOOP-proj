package com.slotsnap.membership.domain.events;

import com.slotsnap.shared.domain.DomainEvent;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.SubscriptionId;
import com.slotsnap.shared.domain.TierCode;
import java.time.Instant;
import java.util.UUID;

/** A member upgraded to a higher tier, with the pro-rated charge that was raised. */
public record MembershipUpgraded(
    UUID eventId,
    Instant occurredAt,
    SubscriptionId subscriptionId,
    MemberId memberId,
    TierCode fromTier,
    TierCode toTier,
    Money proRatedCharge)
    implements DomainEvent {

  public static MembershipUpgraded now(
      SubscriptionId subscriptionId,
      MemberId memberId,
      TierCode fromTier,
      TierCode toTier,
      Money charge) {
    return new MembershipUpgraded(
        UUID.randomUUID(), Instant.now(), subscriptionId, memberId, fromTier, toTier, charge);
  }

  @Override
  public String eventType() {
    return "membership.upgraded";
  }
}
