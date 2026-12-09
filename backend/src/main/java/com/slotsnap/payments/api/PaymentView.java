package com.slotsnap.payments.api;

import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.PaymentId;
import java.time.Instant;

/**
 * Payment attempt returned to the client. {@code mockPaymentId} and {@code testSignature} are set
 * only by the Fake gateway so the web app can complete an offline payment.
 */
public record PaymentView(
    PaymentId id,
    String gateway,
    String orderId,
    String status,
    Money amount,
    String purpose,
    Instant createdAt,
    String mockPaymentId,
    String testSignature) {}
