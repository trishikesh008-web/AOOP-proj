package com.slotsnap.booking.domain;

/**
 * The persisted status of a booking. Legal movement between statuses is owned by {@link
 * BookingState}.
 */
public enum BookingStatus {
  REQUESTED,
  PENDING_PAYMENT,
  CONFIRMED,
  COMPLETED,
  CANCELLED,
  EXPIRED,
  NO_SHOW
}
