package com.slotsnap.facility.api;

import com.slotsnap.shared.domain.FacilityId;
import java.time.LocalTime;
import java.util.List;

/** Facility with its operating hours and courts, as published to the web and mobile clients. */
public record FacilitySnapshot(
    FacilityId id,
    String name,
    String address,
    String city,
    String timezone,
    LocalTime opensAt,
    LocalTime closesAt,
    List<CourtSnapshot> courts) {}
