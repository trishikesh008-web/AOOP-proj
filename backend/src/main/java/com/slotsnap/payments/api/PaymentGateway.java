package com.slotsnap.payments.api;

import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.PaymentId;

/**
 * Gateway abstraction. Razorpay test mode and the deterministic FakeGateway implement exactly the
 * same contract, so the rest of the system cannot tell them apart.
 */
public interface PaymentGateway {

  /** Stable gateway name persisted on payments ({@code FAKE} or {@code RAZORPAY}). */
  String name();

  OrderResult createOrder(OrderRequest request);

  boolean verifyPayment(VerifyRequest request);

  RefundResult refund(RefundCommand command);

  /**
   * Charges a saved token without customer interaction. Real gateways require extra permissions for
   * this, so the default implementation reports that it is unsupported; the Fake gateway implements
   * it so offline demos can show instant promotion charges.
   */
  default OrderResult autoCharge(String token, Money amount, String description) {
    return null;
  }

  /** Order creation input. */
  record OrderRequest(MemberId memberId, Money amount, String receipt, String description) {}

  /**
   * Order result. {@code mockPaymentId} and {@code testSignature} are only populated by the Fake
   * gateway so offline demos and tests can complete a payment without Razorpay.
   */
  record OrderResult(
      String orderId, Money amount, String gateway, String mockPaymentId, String testSignature) {}

  /** Confirmation input, mirroring Razorpay checkout fields. */
  record VerifyRequest(String orderId, String paymentId, String signature) {}

  /** Refund input. */
  record RefundCommand(PaymentId paymentId, String gatewayPaymentId, Money amount, String reason) {}

  /** Refund result. */
  record RefundResult(String refundId, String status) {}
}
