package com.slotsnap.booking.domain;

import com.slotsnap.shared.domain.DomainException;

/** Raised when a {@link Slot} breaks a booking-time rule (range, grid, hours, maintenance). */
public class SlotValidationException extends DomainException {

  public SlotValidationException(String code, String message) {
    super(code, message);
  }
}
