package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a refund. */
public record RefundId(UUID value) {

  public RefundId {
    Objects.requireNonNull(value, "refundId");
  }

  public static RefundId newId() {
    return new RefundId(UUID.randomUUID());
  }

  public static RefundId of(UUID value) {
    return new RefundId(value);
  }

  public static RefundId parse(String value) {
    return new RefundId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
