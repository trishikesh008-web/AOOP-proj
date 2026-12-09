package com.slotsnap.booking.domain;

import com.slotsnap.shared.domain.CourtId;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Immutable court time slot expressed in UTC.
 *
 * <p>Construction enforces the two rules that are intrinsic to a slot: the end must be after the
 * start, and the slot must sit on the 30/60 minute booking grid. Rules that depend on a facility
 * (opening hours, maintenance blocks, "not in the past") are enforced by {@link
 * #validateWithin(SlotWindow)}.
 *
 * @param courtId court the slot belongs to
 * @param start inclusive start instant (UTC)
 * @param end exclusive end instant (UTC)
 */
public record Slot(CourtId courtId, Instant start, Instant end) {

  private static final long GRID_MINUTES = 30;

  public Slot {
    Objects.requireNonNull(courtId, "courtId");
    Objects.requireNonNull(start, "start");
    Objects.requireNonNull(end, "end");
    if (!end.isAfter(start)) {
      throw new SlotValidationException(
          "SLOT_INVALID_RANGE", "Slot end (" + end + ") must be after start (" + start + ")");
    }
    long minutes = Duration.between(start, end).toMinutes();
    if (minutes != 30 && minutes != 60) {
      throw new SlotValidationException(
          "SLOT_GRID",
          "Slot duration must be 30 or 60 minutes on the booking grid, got "
              + minutes
              + " minutes");
    }
    if (!start.truncatedTo(ChronoUnit.HOURS).equals(start)
        && !start.truncatedTo(ChronoUnit.HOURS).plus(30, ChronoUnit.MINUTES).equals(start)) {
      throw new SlotValidationException(
          "SLOT_GRID", "Slot must start on the hour or half hour, got " + start);
    }
  }

  /** Creates a slot from a court and instants, applying all intrinsic validation. */
  public static Slot of(CourtId courtId, Instant start, Instant end) {
    return new Slot(courtId, start, end);
  }

  /**
   * True when this slot and {@code other} are on the same court and their time ranges intersect.
   * Touching slots (one ends exactly when the other starts) do not overlap.
   */
  public boolean overlaps(Slot other) {
    Objects.requireNonNull(other, "other");
    return courtId.equals(other.courtId) && start.isBefore(other.end) && other.start.isBefore(end);
  }

  /** True when the instant falls inside {@code [start, end)}. */
  public boolean contains(Instant instant) {
    Objects.requireNonNull(instant, "instant");
    return !instant.isBefore(start) && instant.isBefore(end);
  }

  public Duration duration() {
    return Duration.between(start, end);
  }

  /**
   * Validates facility-specific rules: opening hours in the facility time zone, maintenance blocks,
   * and that the slot is in the future.
   *
   * @throws SlotValidationException with a stable code when a rule is broken
   */
  public Slot validateWithin(SlotWindow window) {
    Objects.requireNonNull(window, "window");
    if (!start.isAfter(window.now())) {
      throw new SlotValidationException("SLOT_IN_PAST", "Slot start " + start + " is in the past");
    }
    if (!window.isWithinOperatingHours(start, end)) {
      throw new SlotValidationException(
          "SLOT_OUTSIDE_HOURS",
          "Slot "
              + window.zone().getId()
              + " "
              + window.localRange(start, end)
              + " is outside operating hours "
              + window.opensAt()
              + "-"
              + window.closesAt());
    }
    window.maintenanceWindows().stream()
        .filter(block -> block.overlaps(start, end))
        .findFirst()
        .ifPresent(
            block -> {
              throw new SlotValidationException(
                  "SLOT_IN_MAINTENANCE",
                  "Slot overlaps maintenance block '"
                      + block.reason()
                      + "' at "
                      + block.startsAt());
            });
    return this;
  }
}
