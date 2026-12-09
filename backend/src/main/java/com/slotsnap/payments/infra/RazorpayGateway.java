package com.slotsnap.payments.infra;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slotsnap.payments.api.PaymentGateway;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Razorpay test-mode adapter. Uses the Orders, Payments refund and signature-verification APIs.
 * Credentials come from the environment; when they are missing the Fake gateway is selected instead
 * (see {@code GatewayConfig}) and the behaviour is documented in docs/DECISIONS.md.
 */
public class RazorpayGateway implements PaymentGateway {

  private static final Logger log = LoggerFactory.getLogger(RazorpayGateway.class);

  private final String keyId;
  private final String keySecret;
  private final RestClient client;
  private final ObjectMapper objectMapper;

  public RazorpayGateway(
      String keyId, String keySecret, String baseUrl, ObjectMapper objectMapper) {
    this.keyId = keyId;
    this.keySecret = keySecret;
    this.objectMapper = objectMapper;
    this.client =
        RestClient.builder()
            .baseUrl(baseUrl == null || baseUrl.isBlank() ? "https://api.razorpay.com" : baseUrl)
            .defaultHeaders(headers -> headers.setBasicAuth(keyId, keySecret))
            .build();
  }

  @Override
  public String name() {
    return "RAZORPAY";
  }

  @Override
  public OrderResult createOrder(OrderRequest request) {
    long paise = request.amount().amount().multiply(BigDecimal.valueOf(100)).longValueExact();
    Map<String, Object> body =
        Map.of(
            "amount",
            paise,
            "currency",
            "INR",
            "receipt",
            request.receipt(),
            "notes",
            Map.of("description", request.description()));
    String response =
        client
            .post()
            .uri("/v1/orders")
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .retrieve()
            .body(String.class);
    try {
      JsonNode json = objectMapper.readTree(response);
      String orderId = json.path("id").asText();
      log.info("Created Razorpay order {} for {} paise", orderId, paise);
      return new OrderResult(orderId, request.amount(), name(), null, null);
    } catch (Exception e) {
      throw new IllegalStateException("Unexpected Razorpay order response", e);
    }
  }

  @Override
  public boolean verifyPayment(VerifyRequest request) {
    if (request.signature() == null) {
      return false;
    }
    String expected = hmac(request.orderId() + "|" + request.paymentId(), keySecret);
    return MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.UTF_8),
        request.signature().getBytes(StandardCharsets.UTF_8));
  }

  @Override
  public RefundResult refund(RefundCommand command) {
    long paise = command.amount().amount().multiply(BigDecimal.valueOf(100)).longValueExact();
    String response =
        client
            .post()
            .uri("/v1/payments/{id}/refund", command.gatewayPaymentId())
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("amount", paise, "notes", Map.of("reason", command.reason())))
            .retrieve()
            .body(String.class);
    try {
      JsonNode json = objectMapper.readTree(response);
      return new RefundResult(json.path("id").asText(), json.path("status").asText("processed"));
    } catch (Exception e) {
      throw new IllegalStateException("Unexpected Razorpay refund response", e);
    }
  }

  /** Verifies the {@code X-Razorpay-Signature} header against the raw webhook body. */
  public static boolean verifyWebhook(String rawBody, String signature, String webhookSecret) {
    if (signature == null || webhookSecret == null || webhookSecret.isBlank()) {
      return false;
    }
    String expected = hmac(rawBody, webhookSecret);
    return MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
  }

  public static String hmac(String payload, String secret) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException("Cannot compute HMAC", e);
    }
  }
}
