package com.slotsnap.booking.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * State pattern for the booking lifecycle.
 *
 * <p>Each concrete state is a class that owns its legal transitions. Moving to any other status
 * raises {@link IllegalStateTransitionException}. The interface is sealed, so switches over states
 * are exhaustive without a {@code default} branch.
 *
 * <pre>
 * REQUESTED -> PENDING_PAYMENT -> CONFIRMED -> COMPLETED
 *      \             \              \-> CANCELLED / NO_SHOW
 *       \-> CONFIRMED  \-> EXPIRED / CANCELLED
 * </pre>
 */
public sealed interface BookingState {

  /** Status represented by this state. */
  BookingStatus status();

  /** Statuses this state may move to. */
  Set<BookingStatus> allowedTransitions();

  /**
   * Applies a transition, returning the new state.
   *
   * @throws IllegalStateTransitionException when the transition is not legal from this state
   */
  default BookingState transitionTo(BookingStatus target) {
    if (!allowedTransitions().contains(target)) {
      throw new IllegalStateTransitionException(status(), target);
    }
    return from(target);
  }

  /** True while the booking occupies a court slot or class seat. */
  default boolean occupiesSeat() {
    return switch (this) {
      case Requested ignored -> true;
      case PendingPayment ignored -> true;
      case Confirmed ignored -> true;
      case Completed ignored -> false;
      case Cancelled ignored -> false;
      case Expired ignored -> false;
      case NoShow ignored -> false;
    };
  }

  /** True when no further transition is possible. */
  default boolean isTerminal() {
    return switch (this) {
      case Completed ignored -> true;
      case Cancelled ignored -> true;
      case Expired ignored -> true;
      case NoShow ignored -> true;
      case Requested ignored -> false;
      case PendingPayment ignored -> false;
      case Confirmed ignored -> false;
    };
  }

  /** True when payment is still required for this booking. */
  default boolean awaitingPayment() {
    return switch (this) {
      case PendingPayment ignored -> true;
      case Requested ignored -> true;
      case Confirmed ignored -> false;
      case Completed ignored -> false;
      case Cancelled ignored -> false;
      case Expired ignored -> false;
      case NoShow ignored -> false;
    };
  }

  static BookingState initial() {
    return new Requested();
  }

  static BookingState from(BookingStatus status) {
    return switch (status) {
      case REQUESTED -> new Requested();
      case PENDING_PAYMENT -> new PendingPayment();
      case CONFIRMED -> new Confirmed();
      case COMPLETED -> new Completed();
      case CANCELLED -> new Cancelled();
      case EXPIRED -> new Expired();
      case NO_SHOW -> new NoShow();
    };
  }

  /** Booking created but not yet priced/paid. */
  final class Requested implements BookingState {
    @Override
    public BookingStatus status() {
      return BookingStatus.REQUESTED;
    }

    @Override
    public Set<BookingStatus> allowedTransitions() {
      return EnumSet.of(
          BookingStatus.PENDING_PAYMENT,
          BookingStatus.CONFIRMED,
          BookingStatus.CANCELLED,
          BookingStatus.EXPIRED);
    }
  }

  /** Slot/seat is held while the member pays; expires after the configured hold. */
  final class PendingPayment implements BookingState {
    @Override
    public BookingStatus status() {
      return BookingStatus.PENDING_PAYMENT;
    }

    @Override
    public Set<BookingStatus> allowedTransitions() {
      return EnumSet.of(BookingStatus.CONFIRMED, BookingStatus.EXPIRED, BookingStatus.CANCELLED);
    }
  }

  /** Paid and confirmed. */
  final class Confirmed implements BookingState {
    @Override
    public BookingStatus status() {
      return BookingStatus.CONFIRMED;
    }

    @Override
    public Set<BookingStatus> allowedTransitions() {
      return EnumSet.of(BookingStatus.COMPLETED, BookingStatus.CANCELLED, BookingStatus.NO_SHOW);
    }
  }

  /** Session happened. */
  final class Completed implements BookingState {
    @Override
    public BookingStatus status() {
      return BookingStatus.COMPLETED;
    }

    @Override
    public Set<BookingStatus> allowedTransitions() {
      return EnumSet.noneOf(BookingStatus.class);
    }
  }

  /** Cancelled by member, admin, or because the class was cancelled. */
  final class Cancelled implements BookingState {
    @Override
    public BookingStatus status() {
      return BookingStatus.CANCELLED;
    }

    @Override
    public Set<BookingStatus> allowedTransitions() {
      return EnumSet.noneOf(BookingStatus.class);
    }
  }

  /** Payment hold elapsed without payment. */
  final class Expired implements BookingState {
    @Override
    public BookingStatus status() {
      return BookingStatus.EXPIRED;
    }

    @Override
    public Set<BookingStatus> allowedTransitions() {
      return EnumSet.noneOf(BookingStatus.class);
    }
  }

  /** Member did not attend a class they had booked. */
  final class NoShow implements BookingState {
    @Override
    public BookingStatus status() {
      return BookingStatus.NO_SHOW;
    }

    @Override
    public Set<BookingStatus> allowedTransitions() {
      return EnumSet.noneOf(BookingStatus.class);
    }
  }
}
