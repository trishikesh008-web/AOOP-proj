package com.slotsnap.booking.domain;

import com.slotsnap.shared.domain.Contracts;

/**
 * Explicit design-by-contract rules for {@code joinClass(memberId, classId)}.
 *
 * <p>Pre-conditions are checked before any seat is claimed; post-conditions are checked after the
 * operation so a bug can never silently leave a member both enrolled and waitlisted, overfill a
 * class, or emit zero/two events.
 */
public final class JoinClassContract {

  private JoinClassContract() {}

  /**
   * Checks every documented pre-condition, each with its own stable error code.
   *
   * @throws com.slotsnap.shared.domain.PreconditionViolationException on the first violated rule
   */
  public static void preconditions(JoinContext context) {
    Contracts.require(context.memberExists(), "MEMBER_NOT_FOUND", "Member does not exist");
    Contracts.require(
        context.subscriptionActive(),
        "MEMBERSHIP_INACTIVE",
        "An active membership subscription is required to join a class");
    Contracts.require(context.classExists(), "CLASS_NOT_FOUND", "Class does not exist");
    Contracts.require(!context.classCancelled(), "CLASS_CANCELLED", "Class has been cancelled");
    Contracts.require(!context.classStarted(), "CLASS_STARTED", "Class has already started");
    Contracts.require(
        context.withinBookingWindow(),
        "OUTSIDE_BOOKING_WINDOW",
        "Class starts beyond the member's " + context.bookingWindowDays() + "-day booking window");
    Contracts.require(
        !context.alreadyEnrolled(), "ALREADY_ENROLLED", "Member is already enrolled in this class");
    Contracts.require(
        !context.alreadyWaitlisted(),
        "ALREADY_WAITLISTED",
        "Member is already on the waitlist for this class");
    Contracts.require(
        context.activeBookings() < context.maxActiveBookings(),
        "MAX_ACTIVE_BOOKINGS",
        "Member already has "
            + context.activeBookings()
            + " active bookings (limit "
            + context.maxActiveBookings()
            + ")");
    Contracts.require(
        !context.overlappingBooking(),
        "BOOKING_OVERLAP",
        "Member already has a booking that overlaps this class");
  }

  /**
   * Checks the documented post-conditions after the join attempt.
   *
   * @throws com.slotsnap.shared.domain.PostconditionViolationException on violation
   */
  public static void postconditions(JoinOutcome outcome) {
    Contracts.ensure(
        outcome.enrolledCount() <= outcome.capacity(),
        "CLASS_OVER_CAPACITY",
        "Enrollment " + outcome.enrolledCount() + " exceeds capacity " + outcome.capacity());
    Contracts.ensure(
        outcome.enrolled() ^ outcome.waitlisted(),
        "JOIN_TARGET_STATE",
        "Member must be in exactly one of {enrolled, waitlisted}");
    Contracts.ensure(
        outcome.eventsEmitted() == 1,
        "JOIN_EVENT_COUNT",
        "Exactly one domain event must be emitted, got " + outcome.eventsEmitted());
  }

  /** Snapshot of everything the pre-conditions need, gathered by the application service. */
  public record JoinContext(
      boolean memberExists,
      boolean subscriptionActive,
      int bookingWindowDays,
      boolean classExists,
      boolean classCancelled,
      boolean classStarted,
      boolean withinBookingWindow,
      boolean alreadyEnrolled,
      boolean alreadyWaitlisted,
      int activeBookings,
      int maxActiveBookings,
      boolean overlappingBooking) {}

  /** Snapshot of the result, used for post-condition checks. */
  public record JoinOutcome(
      boolean enrolled, boolean waitlisted, int enrolledCount, int capacity, int eventsEmitted) {}
}
