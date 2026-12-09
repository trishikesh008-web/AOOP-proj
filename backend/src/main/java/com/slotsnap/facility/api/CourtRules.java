package com.slotsnap.facility.api;

import com.slotsnap.shared.domain.CourtId;
import com.slotsnap.shared.domain.FacilityId;
import com.slotsnap.shared.domain.Money;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

/** Everything the booking context needs to validate and price a court slot. */
public record CourtRules(
    CourtId id,
    FacilityId facilityId,
    String name,
    String sport,
    Money basePrice,
    ZoneId zone,
    LocalTime opensAt,
    LocalTime closesAt,
    boolean active,
    List<MaintenanceWindow> maintenance) {}
