package com.slotsnap.membership.api;

import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TierCode;

/** Editable tier benefits published to booking, payments and admin screens. */
public record TierInfo(
    TierCode code,
    String displayName,
    String perkSummary,
    int bookingWindowDays,
    int discountPercent,
    int monthlyCredits,
    int maxActiveBookings,
    boolean allowsPersonalTraining,
    Money monthlyPrice) {}
