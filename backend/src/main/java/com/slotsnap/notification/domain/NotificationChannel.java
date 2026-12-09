package com.slotsnap.notification.domain;

import java.util.Map;
import java.util.UUID;

/**
 * Delivery channel abstraction (in-app, email, push). Each channel reports a status instead of
 * throwing, so one unavailable channel never blocks the others or the outbox delivery.
 */
public interface NotificationChannel {

  String name();

  DeliveryResult send(Message message);

  /** One message to one recipient. */
  record Message(
      UUID userId,
      String recipient,
      String subject,
      String body,
      NotificationTemplate template,
      Map<String, Object> data) {}

  /** Result of a delivery attempt. */
  record DeliveryResult(String status, String detail) {

    public static DeliveryResult sent() {
      return new DeliveryResult("SENT", null);
    }

    public static DeliveryResult skipped(String reason) {
      return new DeliveryResult("SKIPPED", reason);
    }

    public static DeliveryResult failed(String reason) {
      return new DeliveryResult("FAILED", reason);
    }
  }
}
