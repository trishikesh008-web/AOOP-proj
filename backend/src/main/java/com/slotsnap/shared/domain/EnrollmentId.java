package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a class enrollment. */
public record EnrollmentId(UUID value) {

  public EnrollmentId {
    Objects.requireNonNull(value, "enrollmentId");
  }

  public static EnrollmentId newId() {
    return new EnrollmentId(UUID.randomUUID());
  }

  public static EnrollmentId of(UUID value) {
    return new EnrollmentId(value);
  }

  public static EnrollmentId parse(String value) {
    return new EnrollmentId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
