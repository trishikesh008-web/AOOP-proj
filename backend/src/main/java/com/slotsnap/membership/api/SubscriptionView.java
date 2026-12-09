package com.slotsnap.membership.api;

import com.slotsnap.membership.domain.SubscriptionStatus;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.SubscriptionId;
import com.slotsnap.shared.domain.TierCode;
import java.time.Instant;

/** API-facing subscription summary. */
public record SubscriptionView(
    SubscriptionId id,
    TierCode tier,
    SubscriptionStatus status,
    Instant startedAt,
    Instant expiresAt,
    Money pricePaid,
    long daysRemaining) {}
