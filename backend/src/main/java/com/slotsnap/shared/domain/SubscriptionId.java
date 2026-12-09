package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a membership subscription. */
public record SubscriptionId(UUID value) {

  public SubscriptionId {
    Objects.requireNonNull(value, "subscriptionId");
  }

  public static SubscriptionId newId() {
    return new SubscriptionId(UUID.randomUUID());
  }

  public static SubscriptionId of(UUID value) {
    return new SubscriptionId(value);
  }

  public static SubscriptionId parse(String value) {
    return new SubscriptionId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
