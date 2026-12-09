package com.slotsnap.facility.domain;

import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.Contracts;
import com.slotsnap.shared.domain.CourtId;
import com.slotsnap.shared.domain.FacilityId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TrainerId;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * A scheduled class with a hard capacity invariant: {@code 0 <= seatsTaken <= capacity}, always.
 * {@link #claimSeat()} and {@link #releaseSeat()} return new instances and re-check the invariant,
 * mirroring the database's {@code class_capacity_respected} CHECK constraint.
 */
public record FitnessClass(
    ClassId id,
    FacilityId facilityId,
    CourtId courtId,
    TrainerId trainerId,
    String title,
    String sport,
    Instant startsAt,
    Instant endsAt,
    int capacity,
    int seatsTaken,
    Money basePrice,
    ClassStatus status) {

  public FitnessClass {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(facilityId, "facilityId");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(sport, "sport");
    Objects.requireNonNull(startsAt, "startsAt");
    Objects.requireNonNull(endsAt, "endsAt");
    Objects.requireNonNull(basePrice, "basePrice");
    Objects.requireNonNull(status, "status");
    Contracts.require(capacity > 0, "CLASS_CAPACITY_INVALID", "Class capacity must be positive");
    Contracts.require(
        endsAt.isAfter(startsAt), "CLASS_PERIOD_INVALID", "Class must end after it starts");
    Contracts.invariant(
        seatsTaken >= 0,
        "CLASS_SEATS_INVALID",
        "Seats taken cannot be negative, got " + seatsTaken);
    Contracts.invariant(
        seatsTaken <= capacity,
        "CLASS_OVER_CAPACITY",
        "Attendance " + seatsTaken + " cannot exceed capacity " + capacity + " for class " + id);
  }

  public boolean hasSpace() {
    return seatsTaken < capacity;
  }

  public int seatsAvailable() {
    return capacity - seatsTaken;
  }

  public Duration duration() {
    return Duration.between(startsAt, endsAt);
  }

  public boolean hasStarted(Instant now) {
    return !now.isBefore(startsAt);
  }

  /** Claims one seat; the returned class always satisfies the capacity invariant. */
  public FitnessClass claimSeat() {
    Contracts.require(
        status == ClassStatus.SCHEDULED,
        "CLASS_NOT_BOOKABLE",
        "Class " + id + " is " + status + " and cannot be booked");
    Contracts.require(
        hasSpace(), "CLASS_FULL", "Class " + id + " is full (" + seatsTaken + "/" + capacity + ")");
    FitnessClass updated =
        new FitnessClass(
            id,
            facilityId,
            courtId,
            trainerId,
            title,
            sport,
            startsAt,
            endsAt,
            capacity,
            seatsTaken + 1,
            basePrice,
            status);
    Contracts.ensure(
        updated.seatsTaken() <= updated.capacity(),
        "CLASS_OVER_CAPACITY",
        "Seat claim would overfill class " + id);
    return updated;
  }

  /** Releases one seat; never drops below zero. */
  public FitnessClass releaseSeat() {
    Contracts.require(
        seatsTaken > 0, "CLASS_NO_SEATS_TAKEN", "Class " + id + " has no seats to release");
    return new FitnessClass(
        id,
        facilityId,
        courtId,
        trainerId,
        title,
        sport,
        startsAt,
        endsAt,
        capacity,
        seatsTaken - 1,
        basePrice,
        status);
  }

  public FitnessClass cancel() {
    Contracts.require(
        status == ClassStatus.SCHEDULED,
        "CLASS_NOT_CANCELLABLE",
        "Class " + id + " is already " + status);
    return new FitnessClass(
        id,
        facilityId,
        courtId,
        trainerId,
        title,
        sport,
        startsAt,
        endsAt,
        capacity,
        seatsTaken,
        basePrice,
        ClassStatus.CANCELLED);
  }
}
