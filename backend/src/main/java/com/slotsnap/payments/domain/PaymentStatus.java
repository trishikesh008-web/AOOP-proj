package com.slotsnap.payments.domain;

/** Payment lifecycle. */
public enum PaymentStatus {
  CREATED,
  AUTHORIZED,
  CAPTURED,
  FAILED,
  REFUNDED
}
