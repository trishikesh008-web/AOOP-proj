package com.slotsnap.booking.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * The facility rules a {@link Slot} must respect: operating hours in the facility time zone,
 * maintenance blocks, and the current instant used for "not in the past" checks.
 */
public record SlotWindow(
    ZoneId zone,
    LocalTime opensAt,
    LocalTime closesAt,
    List<MaintenanceWindow> maintenanceWindows,
    Instant now) {

  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

  public SlotWindow {
    Objects.requireNonNull(zone, "zone");
    Objects.requireNonNull(opensAt, "opensAt");
    Objects.requireNonNull(closesAt, "closesAt");
    Objects.requireNonNull(now, "now");
    maintenanceWindows = List.copyOf(maintenanceWindows == null ? List.of() : maintenanceWindows);
    if (!closesAt.isAfter(opensAt)) {
      throw new IllegalArgumentException("closesAt must be after opensAt");
    }
  }

  /** True when both slot boundaries fall inside opening hours on the same local day. */
  public boolean isWithinOperatingHours(Instant start, Instant end) {
    LocalTime localStart = start.atZone(zone).toLocalTime();
    LocalTime localEnd = end.atZone(zone).toLocalTime();
    boolean sameDay = start.atZone(zone).toLocalDate().equals(end.atZone(zone).toLocalDate());
    // A slot ending exactly at closing time is allowed.
    boolean endAllowed = localEnd.equals(closesAt) || localEnd.isBefore(closesAt);
    return sameDay
        && !localStart.isBefore(opensAt)
        && localStart.isBefore(closesAt)
        && endAllowed
        && localEnd.isAfter(localStart);
  }

  public LocalDate localDate(Instant instant) {
    return instant.atZone(zone).toLocalDate();
  }

  public String localRange(Instant start, Instant end) {
    return start.atZone(zone).toLocalTime().format(TIME)
        + "-"
        + end.atZone(zone).toLocalTime().format(TIME);
  }

  /** A maintenance window on a court. */
  public record MaintenanceWindow(Instant startsAt, Instant endsAt, String reason) {

    public MaintenanceWindow {
      Objects.requireNonNull(startsAt, "startsAt");
      Objects.requireNonNull(endsAt, "endsAt");
      Objects.requireNonNull(reason, "reason");
      if (!endsAt.isAfter(startsAt)) {
        throw new IllegalArgumentException("Maintenance end must be after start");
      }
    }

    public boolean overlaps(Instant start, Instant end) {
      return startsAt.isBefore(end) && start.isBefore(endsAt);
    }
  }
}
