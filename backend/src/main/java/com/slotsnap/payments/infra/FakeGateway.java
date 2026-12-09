package com.slotsnap.payments.infra;

import com.slotsnap.payments.api.PaymentGateway;
import com.slotsnap.shared.domain.Money;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Deterministic in-process gateway for tests and offline demos. It mimics Razorpay's
 * order/payment/signature/refund flow without any network calls.
 *
 * <p>Order creation returns a mock payment id and a signature computed the same way Razorpay signs
 * checkout responses: {@code HMAC-SHA256(orderId + "|" + paymentId)}. Verifying the same pair
 * succeeds; any other pair fails.
 */
public class FakeGateway implements PaymentGateway {

  private final String secret;

  public FakeGateway(String secret) {
    this.secret = secret == null || secret.isBlank() ? "fake-gateway-secret" : secret;
  }

  @Override
  public String name() {
    return "FAKE";
  }

  @Override
  public OrderResult createOrder(OrderRequest request) {
    String orderId = "fake_order_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    String paymentId = "fake_pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    String signature = sign(orderId + "|" + paymentId);
    return new OrderResult(orderId, request.amount(), name(), paymentId, signature);
  }

  @Override
  public boolean verifyPayment(VerifyRequest request) {
    if (request.orderId() == null || request.paymentId() == null || request.signature() == null) {
      return false;
    }
    return MessageDigest.isEqual(
        sign(request.orderId() + "|" + request.paymentId()).getBytes(StandardCharsets.UTF_8),
        request.signature().getBytes(StandardCharsets.UTF_8));
  }

  @Override
  public RefundResult refund(RefundCommand command) {
    Money amount = command.amount();
    return new RefundResult(
        "fake_refund_"
            + Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(
                    (command.paymentId() + amount.amount().toPlainString())
                        .getBytes(StandardCharsets.UTF_8))
                .substring(0, 12),
        "processed");
  }

  @Override
  public OrderResult autoCharge(String token, Money amount, String description) {
    String orderId =
        "fake_order_saved_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    String paymentId =
        "fake_pay_saved_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    return new OrderResult(orderId, amount, name(), paymentId, sign(orderId + "|" + paymentId));
  }

  /** HMAC used for signatures; exposed so tests can build valid payloads. */
  public String sign(String payload) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException("Cannot sign fake payment payload", e);
    }
  }
}
