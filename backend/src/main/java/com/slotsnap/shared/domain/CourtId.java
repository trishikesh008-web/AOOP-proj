package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a court. A {@code MemberId} cannot be passed here. */
public record CourtId(UUID value) {

  public CourtId {
    Objects.requireNonNull(value, "courtId");
  }

  public static CourtId newId() {
    return new CourtId(UUID.randomUUID());
  }

  public static CourtId of(UUID value) {
    return new CourtId(value);
  }

  public static CourtId parse(String value) {
    return new CourtId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
