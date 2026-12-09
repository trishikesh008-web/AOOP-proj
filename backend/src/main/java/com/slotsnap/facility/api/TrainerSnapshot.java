package com.slotsnap.facility.api;

import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TrainerId;

/** Read-only trainer view. */
public record TrainerSnapshot(
    TrainerId id,
    String displayName,
    String bio,
    String sport,
    Money hourlyRate,
    boolean active,
    boolean linkedToLogin) {}
