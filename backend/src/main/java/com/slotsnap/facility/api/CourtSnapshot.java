package com.slotsnap.facility.api;

import com.slotsnap.shared.domain.CourtId;
import com.slotsnap.shared.domain.FacilityId;
import com.slotsnap.shared.domain.Money;
import java.time.LocalTime;
import java.time.ZoneId;

/** Read-only court view with its facility context. */
public record CourtSnapshot(
    CourtId id,
    FacilityId facilityId,
    String name,
    String sport,
    Money basePrice,
    boolean active,
    String facilityName,
    ZoneId zone,
    LocalTime opensAt,
    LocalTime closesAt) {}
