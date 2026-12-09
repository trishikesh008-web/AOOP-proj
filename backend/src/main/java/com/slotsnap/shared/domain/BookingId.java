package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a booking. */
public record BookingId(UUID value) {

  public BookingId {
    Objects.requireNonNull(value, "bookingId");
  }

  public static BookingId newId() {
    return new BookingId(UUID.randomUUID());
  }

  public static BookingId of(UUID value) {
    return new BookingId(value);
  }

  public static BookingId parse(String value) {
    return new BookingId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
