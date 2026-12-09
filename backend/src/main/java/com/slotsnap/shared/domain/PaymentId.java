package com.slotsnap.shared.domain;

import java.util.Objects;
import java.util.UUID;

/** Strongly typed identifier for a payment. */
public record PaymentId(UUID value) {

  public PaymentId {
    Objects.requireNonNull(value, "paymentId");
  }

  public static PaymentId newId() {
    return new PaymentId(UUID.randomUUID());
  }

  public static PaymentId of(UUID value) {
    return new PaymentId(value);
  }

  public static PaymentId parse(String value) {
    return new PaymentId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
