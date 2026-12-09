package com.slotsnap.notification.app;

import com.slotsnap.notification.domain.NotificationTemplate;
import com.slotsnap.shared.domain.EventEnvelope;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.outbox.DomainEventHandler;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Observer listener that turns domain events into in-app, email and push notifications using the
 * templates required by the platform. Adding this listener required no change to publishers.
 */
@Component
public class NotificationListener implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);
  private static final DateTimeFormatter WHEN =
      DateTimeFormatter.ofPattern("dd MMM, HH:mm").withZone(ZoneId.of("Asia/Kolkata"));

  private static final Set<String> SUPPORTED =
      Set.of(
          "booking.confirmed",
          "booking.requested",
          "booking.cancelled",
          "booking.expired",
          "waitlist.joined",
          "waitlist.promoted",
          "payment.failed",
          "payment.due",
          "refund.processed",
          "membership.expiring",
          "membership.subscribed");

  private final NotificationService notifications;

  public NotificationListener(NotificationService notifications) {
    this.notifications = notifications;
  }

  @Override
  public String consumerName() {
    return "notifications";
  }

  @Override
  public boolean supports(String eventType) {
    return SUPPORTED.contains(eventType);
  }

  @Override
  public void handle(EventEnvelope event) {
    String memberId = event.payload().path("memberId").path("value").asText(null);
    if (memberId == null) {
      return;
    }
    MemberId member = MemberId.of(UUID.fromString(memberId));
    try {
      switch (event.eventType()) {
        case "booking.confirmed" ->
            send(
                member,
                event,
                NotificationTemplate.BOOKING_CONFIRMED,
                "Booking confirmed",
                "Your booking "
                    + text(event, "reference")
                    + " is confirmed for "
                    + when(event)
                    + ". Show this at the front desk.",
                "/bookings");
        case "booking.requested" ->
            send(
                member,
                event,
                NotificationTemplate.PAYMENT_HOLD,
                "Complete your booking payment",
                "Seat held for booking "
                    + text(event, "reference")
                    + ". Complete payment before "
                    + WHEN.format(instant(event, "holdExpiresAt"))
                    + " or it will be released.",
                "/bookings");
        case "booking.cancelled" ->
            send(
                member,
                event,
                NotificationTemplate.BOOKING_CANCELLED_REFUND,
                "Booking cancelled",
                "Booking cancelled. Refund due: INR "
                    + money(event, "refundAmount")
                    + ". It reaches your account in 5-7 working days.",
                "/bookings");
        case "booking.expired" ->
            send(
                member,
                event,
                NotificationTemplate.HOLD_EXPIRING,
                "Payment hold expired",
                "Your held booking expired because payment was not completed. The slot was released.",
                "/bookings");
        case "waitlist.joined" ->
            send(
                member,
                event,
                NotificationTemplate.WAITLIST_JOINED,
                "You joined the waitlist",
                "You are number "
                    + event.payload().path("position").asInt()
                    + " on the waitlist for "
                    + text(event, "classTitle")
                    + ".",
                "/classes");
        case "waitlist.promoted" -> {
          boolean confirmed = event.payload().path("confirmed").asBoolean(false);
          send(
              member,
              event,
              NotificationTemplate.WAITLIST_PROMOTED,
              confirmed ? "You're in!" : "A seat opened up",
              confirmed
                  ? "Your class credit covered " + text(event, "classTitle") + ". You are enrolled."
                  : "A seat opened for "
                      + text(event, "classTitle")
                      + ". Pay before "
                      + WHEN.format(instant(event, "holdExpiresAt"))
                      + " to keep it.",
              "/classes");
        }
        case "payment.failed" ->
            send(
                member,
                event,
                NotificationTemplate.PAYMENT_FAILED,
                "Payment failed",
                "We could not process your payment: " + text(event, "reason") + ".",
                "/bookings");
        case "payment.due" ->
            send(
                member,
                event,
                NotificationTemplate.PAYMENT_DUE,
                "Additional payment due",
                "An extra INR "
                    + money(event, "amount")
                    + " is due after your reschedule: "
                    + text(event, "reason"),
                "/bookings");
        case "refund.processed" ->
            send(
                member,
                event,
                NotificationTemplate.REFUND_ISSUED,
                "Refund processed",
                "INR " + money(event, "amount") + " was refunded to your payment method.",
                "/bookings");
        case "membership.expiring" ->
            send(
                member,
                event,
                NotificationTemplate.MEMBERSHIP_EXPIRING,
                "Membership expiring",
                "Your membership expires in "
                    + event.payload().path("daysLeft").asLong()
                    + " day(s), on "
                    + WHEN.format(instant(event, "expiresAt"))
                    + ". Renew to keep your booking window.",
                "/membership");
        case "membership.subscribed" ->
            send(
                member,
                event,
                NotificationTemplate.WELCOME,
                "Membership active",
                "Your "
                    + text(event, "tier")
                    + " membership is active until "
                    + WHEN.format(instant(event, "expiresAt"))
                    + ".",
                "/membership");
        default -> {
          // not a notification event
        }
      }
    } catch (RuntimeException e) {
      log.warn("Notification for {} failed: {}", event.eventType(), e.getMessage());
    }
  }

  private void send(
      MemberId member,
      EventEnvelope event,
      NotificationTemplate template,
      String subject,
      String body,
      String route) {
    notifications.notifyMember(
        member,
        template,
        subject,
        body,
        event.eventId() + ":" + template.name(),
        Map.of("route", route, "eventType", event.eventType()));
  }

  private static String text(EventEnvelope event, String field) {
    return event.payload().path(field).asText("");
  }

  private static Instant instant(EventEnvelope event, String field) {
    String value = event.payload().path(field).asText(null);
    return value == null ? Instant.now() : Instant.parse(value);
  }

  private static String when(EventEnvelope event) {
    return WHEN.format(instant(event, "slotStart"));
  }

  private static String money(EventEnvelope event, String field) {
    return event.payload().path(field).path("amount").asText("0.00");
  }
}
