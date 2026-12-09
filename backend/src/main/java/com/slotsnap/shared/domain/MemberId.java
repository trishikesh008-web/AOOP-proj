package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a member. A {@code CourtId} cannot be passed here. */
public record MemberId(UUID value) {

  public MemberId {
    Objects.requireNonNull(value, "memberId");
  }

  public static MemberId newId() {
    return new MemberId(UUID.randomUUID());
  }

  public static MemberId of(UUID value) {
    return new MemberId(value);
  }

  public static MemberId parse(String value) {
    return new MemberId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
