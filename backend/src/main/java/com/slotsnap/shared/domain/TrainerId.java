package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a trainer. */
public record TrainerId(UUID value) {

  public TrainerId {
    Objects.requireNonNull(value, "trainerId");
  }

  public static TrainerId newId() {
    return new TrainerId(UUID.randomUUID());
  }

  public static TrainerId of(UUID value) {
    return new TrainerId(value);
  }

  public static TrainerId parse(String value) {
    return new TrainerId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
