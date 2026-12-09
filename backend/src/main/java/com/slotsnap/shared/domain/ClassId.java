package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a fitness class session. */
public record ClassId(UUID value) {

  public ClassId {
    Objects.requireNonNull(value, "classId");
  }

  public static ClassId newId() {
    return new ClassId(UUID.randomUUID());
  }

  public static ClassId of(UUID value) {
    return new ClassId(value);
  }

  public static ClassId parse(String value) {
    return new ClassId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
