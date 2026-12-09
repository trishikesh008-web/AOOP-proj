package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a waitlist entry. */
public record WaitlistEntryId(UUID value) {

  public WaitlistEntryId {
    Objects.requireNonNull(value, "waitlistEntryId");
  }

  public static WaitlistEntryId newId() {
    return new WaitlistEntryId(UUID.randomUUID());
  }

  public static WaitlistEntryId of(UUID value) {
    return new WaitlistEntryId(value);
  }

  public static WaitlistEntryId parse(String value) {
    return new WaitlistEntryId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
