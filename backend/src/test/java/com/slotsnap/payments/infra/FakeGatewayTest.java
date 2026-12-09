package com.slotsnap.payments.infra;

import static org.assertj.core.api.Assertions.assertThat;

import com.slotsnap.payments.api.PaymentGateway;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FakeGatewayTest {

  private final FakeGateway gateway = new FakeGateway("test-secret");

  private static PaymentGateway.OrderRequest order() {
    return new PaymentGateway.OrderRequest(
        MemberId.of(UUID.randomUUID()), Money.rupees(1200), "REF-1", "Court booking");
  }

  @Test
  void acceptsTheSignatureItIssued() {
    PaymentGateway.OrderResult result = gateway.createOrder(order());
    assertThat(result.mockPaymentId()).isNotBlank();
    assertThat(result.testSignature()).isNotBlank();
    assertThat(
            gateway.verifyPayment(
                new PaymentGateway.VerifyRequest(
                    result.orderId(), result.mockPaymentId(), result.testSignature())))
        .isTrue();
  }

  @Test
  void rejectsTamperedPayloads() {
    PaymentGateway.OrderResult result = gateway.createOrder(order());
    assertThat(
            gateway.verifyPayment(
                new PaymentGateway.VerifyRequest(
                    result.orderId(), result.mockPaymentId() + "x", result.testSignature())))
        .isFalse();
    assertThat(
            gateway.verifyPayment(
                new PaymentGateway.VerifyRequest(result.orderId(), result.mockPaymentId(), "bad")))
        .isFalse();
    assertThat(gateway.verifyPayment(new PaymentGateway.VerifyRequest(null, null, null))).isFalse();
  }

  @Test
  void signatureIsDeterministicForTheSamePayload() {
    assertThat(gateway.sign("a|b")).isEqualTo(gateway.sign("a|b"));
    assertThat(gateway.sign("a|b")).isNotEqualTo(gateway.sign("a|c"));
  }

  @Test
  void autoChargeProducesAVerifiableOrder() {
    PaymentGateway.OrderResult result = gateway.autoCharge("tok_1", Money.rupees(500), "Promotion");
    assertThat(result).isNotNull();
    assertThat(
            gateway.verifyPayment(
                new PaymentGateway.VerifyRequest(
                    result.orderId(), result.mockPaymentId(), result.testSignature())))
        .isTrue();
  }

  @Test
  void refundReturnsANonBlankId() {
    PaymentGateway.RefundResult refund =
        gateway.refund(
            new PaymentGateway.RefundCommand(
                com.slotsnap.shared.domain.PaymentId.of(UUID.randomUUID()),
                "fake_pay_1",
                Money.rupees(250),
                "Cancelled"));
    assertThat(refund.refundId()).startsWith("fake_refund_");
    assertThat(refund.status()).isEqualTo("processed");
  }
}
