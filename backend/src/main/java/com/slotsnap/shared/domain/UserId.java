package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a login account. */
public record UserId(UUID value) {

  public UserId {
    Objects.requireNonNull(value, "userId");
  }

  public static UserId newId() {
    return new UserId(UUID.randomUUID());
  }

  public static UserId of(UUID value) {
    return new UserId(value);
  }

  public static UserId parse(String value) {
    return new UserId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
