package com.slotsnap.payments.domain;

import com.slotsnap.shared.domain.DomainException;

/** Signature verification or gateway capture failed (HTTP 402). */
public class PaymentDeclinedException extends DomainException {

  public PaymentDeclinedException(String message) {
    super("PAYMENT_DECLINED", message);
  }
}
