package com.slotsnap.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.slotsnap.shared.domain.CourtId;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SlotTest {

  private static final CourtId COURT = CourtId.of(UUID.randomUUID());
  private static final CourtId OTHER = CourtId.of(UUID.randomUUID());
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
  private static final Instant START = Instant.parse("2026-12-10T06:00:00Z");

  private static Instant plus(Instant instant, long minutes) {
    return instant.plus(Duration.ofMinutes(minutes));
  }

  @Test
  void acceptsThirtyAndSixtyMinuteSlotsOnTheGrid() {
    assertThat(Slot.of(COURT, START, plus(START, 30)).duration()).isEqualTo(Duration.ofMinutes(30));
    assertThat(Slot.of(COURT, START, plus(START, 60)).duration()).isEqualTo(Duration.ofMinutes(60));
  }

  @Test
  void rejectsEndBeforeStart() {
    assertThatThrownBy(() -> Slot.of(COURT, START, START))
        .isInstanceOf(SlotValidationException.class)
        .hasFieldOrPropertyWithValue("code", "SLOT_INVALID_RANGE");
  }

  @Test
  void rejectsDurationsOffTheGrid() {
    assertThatThrownBy(() -> Slot.of(COURT, START, plus(START, 45)))
        .isInstanceOf(SlotValidationException.class)
        .hasFieldOrPropertyWithValue("code", "SLOT_GRID");
  }

  @Test
  void rejectsStartsOffTheHalfHourGrid() {
    Instant offGrid = START.plus(Duration.ofMinutes(10));
    assertThatThrownBy(() -> Slot.of(COURT, offGrid, plus(offGrid, 30)))
        .isInstanceOf(SlotValidationException.class)
        .hasFieldOrPropertyWithValue("code", "SLOT_GRID");
  }

  @Test
  void overlapIgnoresTouchingSlotsAndOtherCourts() {
    Slot slot = Slot.of(COURT, START, plus(START, 60));
    assertThat(slot.overlaps(Slot.of(COURT, plus(START, 30), plus(START, 60)))).isTrue();
    assertThat(slot.overlaps(Slot.of(COURT, plus(START, 60), plus(START, 120)))).isFalse();
    assertThat(slot.overlaps(Slot.of(OTHER, START, plus(START, 60)))).isFalse();
  }

  @Test
  void containsIsHalfOpen() {
    Slot slot = Slot.of(COURT, START, plus(START, 60));
    assertThat(slot.contains(START)).isTrue();
    assertThat(slot.contains(plus(START, 59))).isTrue();
    assertThat(slot.contains(plus(START, 60))).isFalse();
  }

  @Test
  void validateWithinRejectsPastSlots() {
    SlotWindow window =
        new SlotWindow(ZONE, LocalTime.of(6, 0), LocalTime.of(22, 0), List.of(), plus(START, 1));
    assertThatThrownBy(() -> Slot.of(COURT, START, plus(START, 60)).validateWithin(window))
        .isInstanceOf(SlotValidationException.class)
        .hasFieldOrPropertyWithValue("code", "SLOT_IN_PAST");
  }

  @Test
  void validateWithinRejectsSlotsOutsideOpeningHours() {
    SlotWindow window =
        new SlotWindow(
            ZONE, LocalTime.of(6, 0), LocalTime.of(22, 0), List.of(), START.minusSeconds(1));
    // 06:00Z is 11:30 IST; a 23:30 IST slot is outside 06:00-22:00.
    Instant late = Instant.parse("2026-12-10T18:00:00Z");
    assertThatThrownBy(() -> Slot.of(COURT, late, plus(late, 60)).validateWithin(window))
        .isInstanceOf(SlotValidationException.class)
        .hasFieldOrPropertyWithValue("code", "SLOT_OUTSIDE_HOURS");
  }

  @Test
  void validateWithinRejectsMaintenanceOverlap() {
    SlotWindow window =
        new SlotWindow(
            ZONE,
            LocalTime.of(6, 0),
            LocalTime.of(23, 0),
            List.of(new SlotWindow.MaintenanceWindow(START, plus(START, 60), "Resurfacing")),
            START.minusSeconds(60));
    assertThatThrownBy(() -> Slot.of(COURT, START, plus(START, 60)).validateWithin(window))
        .isInstanceOf(SlotValidationException.class)
        .hasFieldOrPropertyWithValue("code", "SLOT_IN_MAINTENANCE");
  }

  @Test
  void validateWithinAcceptsAValidFutureSlot() {
    SlotWindow window =
        new SlotWindow(
            ZONE, LocalTime.of(6, 0), LocalTime.of(23, 0), List.of(), START.minusSeconds(60));
    assertThat(Slot.of(COURT, START, plus(START, 60)).validateWithin(window)).isNotNull();
  }
}
