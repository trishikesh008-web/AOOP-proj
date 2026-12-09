package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a facility. */
public record FacilityId(UUID value) {

  public FacilityId {
    Objects.requireNonNull(value, "facilityId");
  }

  public static FacilityId newId() {
    return new FacilityId(UUID.randomUUID());
  }

  public static FacilityId of(UUID value) {
    return new FacilityId(value);
  }

  public static FacilityId parse(String value) {
    return new FacilityId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
