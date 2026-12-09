package com.slotsnap.facility.api;

import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.CourtId;
import com.slotsnap.shared.domain.FacilityId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TrainerId;
import java.time.Instant;
import java.time.ZoneId;

/** Read-only class view published to booking, notifications and the web app. */
public record ClassSnapshot(
    ClassId id,
    FacilityId facilityId,
    CourtId courtId,
    TrainerId trainerId,
    String trainerName,
    String title,
    String sport,
    Instant startsAt,
    Instant endsAt,
    int capacity,
    int seatsTaken,
    Money basePrice,
    String status,
    String facilityName,
    ZoneId zone) {

  public int seatsAvailable() {
    return Math.max(0, capacity - seatsTaken);
  }
}
