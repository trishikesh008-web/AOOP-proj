package com.slotsnap.payments.api;

import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.PaymentId;
import com.slotsnap.shared.domain.SubscriptionId;

/** Published payment operations the membership context may call. */
public interface PaymentPort {

  /** Charges membership dues through the configured gateway (Fake in sandbox). */
  PaymentReceipt chargeMembership(
      MemberId memberId,
      SubscriptionId subscriptionId,
      Money amount,
      String description,
      String idempotencyKey);

  /** Receipt describing a successful charge. */
  record PaymentReceipt(PaymentId paymentId, String gateway, String status) {}
}
