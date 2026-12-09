package com.slotsnap.booking.domain;

import com.slotsnap.shared.domain.DomainException;

/** Raised when a booking is asked to move to a status that its current state forbids. */
public class IllegalStateTransitionException extends DomainException {

  public IllegalStateTransitionException(BookingStatus from, BookingStatus to) {
    super("ILLEGAL_STATE_TRANSITION", "Booking cannot move from " + from + " to " + to);
  }
}
