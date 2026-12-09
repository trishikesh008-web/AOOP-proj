package com.slotsnap.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.slotsnap.payments.infra.RazorpayGateway;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Razorpay webhook handling: the raw body is verified against the signature header, every event id
 * is stored once, and a replay never captures the same payment or confirms the same booking twice.
 */
class RazorpayWebhookIT extends AbstractIntegrationTest {

  private static final String WEBHOOK_PATH = "/api/payments/webhook/razorpay";

  @Test
  @DisplayName("a captured webhook confirms the booking once, and a replay changes nothing")
  void replayedCapturedWebhookIsAppliedOnce() {
    Scenario scenario = prepare("replay");
    String body = capturedBody(scenario.orderId(), "pay_it_replay");
    String signature = RazorpayGateway.hmac(body, WEBHOOK_SECRET);

    assertThat(postWebhook(body, signature, "evt_it_replay")).isEqualTo(200);
    assertThat(postWebhook(body, signature, "evt_it_replay"))
        .as("the gateway retries until it gets a 2xx, so the replay must also succeed")
        .isEqualTo(200);

    assertThat(count("select count(*) from webhook_event where event_id = ?", "evt_it_replay"))
        .as("the event id is stored exactly once")
        .isEqualTo(1);
    assertThat(statusOf("payment", scenario.paymentId())).isEqualTo("CAPTURED");
    assertThat(statusOf("booking", scenario.bookingId())).isEqualTo("CONFIRMED");
    assertThat(count("select count(*) from outbox_event where event_type = 'booking.confirmed'"))
        .as("the booking is confirmed once, not once per delivery")
        .isEqualTo(1);
    assertThat(count("select count(*) from outbox_event where event_type like 'payment.%'"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("a second event id for the same order does not capture the payment again")
  void aSecondEventIdForTheSameOrderDoesNotDoubleConfirm() {
    Scenario scenario = prepare("second-event");
    String body = capturedBody(scenario.orderId(), "pay_it_second");

    assertThat(postWebhook(body, RazorpayGateway.hmac(body, WEBHOOK_SECRET), "evt_it_first"))
        .isEqualTo(200);
    assertThat(postWebhook(body, RazorpayGateway.hmac(body, WEBHOOK_SECRET), "evt_it_second"))
        .isEqualTo(200);

    assertThat(count("select count(*) from webhook_event")).isEqualTo(2);
    assertThat(count("select count(*) from outbox_event where event_type = 'booking.confirmed'"))
        .isEqualTo(1);
    assertThat(count("select count(*) from payment where status = 'CAPTURED'")).isEqualTo(1);
  }

  @Test
  @DisplayName("a wrong signature is rejected and nothing is stored")
  void wrongSignatureIsRejected() {
    Scenario scenario = prepare("bad-signature");
    String body = capturedBody(scenario.orderId(), "pay_it_bad");

    assertThat(postWebhook(body, "not-a-valid-signature", "evt_it_bad")).isEqualTo(401);

    assertThat(count("select count(*) from webhook_event")).isZero();
    assertThat(statusOf("payment", scenario.paymentId())).isEqualTo("CREATED");
    assertThat(statusOf("booking", scenario.bookingId())).isEqualTo("PENDING_PAYMENT");
  }

  private int postWebhook(String body, String signature, String eventId) {
    HttpResponse<String> response =
        send(
            jsonPost(
                WEBHOOK_PATH,
                body,
                Map.of("X-Razorpay-Signature", signature, "X-Razorpay-Event-Id", eventId)));
    return response.statusCode();
  }

  private String capturedBody(String orderId, String gatewayPaymentId) {
    return ("{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{"
            + "\"id\":\"%s\",\"order_id\":\"%s\",\"amount\":50000,\"currency\":\"INR\","
            + "\"status\":\"captured\"}}}}")
        .formatted(gatewayPaymentId, orderId);
  }

  /** A pending court booking with a Razorpay order in CREATED state, as the checkout leaves it. */
  private Scenario prepare(String label) {
    MemberFixture member = createMember("webhook-" + label);
    Venue venue = createVenue("Webhook Arena " + label);
    UUID bookingId =
        createPendingCourtBooking(
            member,
            venue,
            "SS-WH" + label.replace("-", "").toUpperCase(),
            hoursFromNow(24),
            hoursFromNow(25),
            "500.00");
    UUID paymentId = UUID.randomUUID();
    String orderId = "order_it_" + label;
    jdbc.update(
        "insert into payment (id, booking_id, member_id, purpose, gateway, order_id, status, amount)"
            + " values (?, ?, ?, 'BOOKING', 'RAZORPAY', ?, 'CREATED', 500.00)",
        paymentId,
        bookingId,
        member.memberId(),
        orderId);
    return new Scenario(bookingId, paymentId, orderId);
  }

  private record Scenario(UUID bookingId, UUID paymentId, String orderId) {}
}
