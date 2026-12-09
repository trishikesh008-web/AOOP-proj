package com.slotsnap.notification.app;

import com.slotsnap.notification.domain.NotificationChannel;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Expo push channel. Messages carry a deep link route in {@code data} so tapping a notification
 * opens the relevant screen. Missing tokens are skipped rather than treated as errors.
 */
@Component
public class PushChannel implements NotificationChannel {

  private static final Logger log = LoggerFactory.getLogger(PushChannel.class);

  private final RestClient client =
      RestClient.builder().baseUrl("https://exp.host/--/api/v2/push/send").build();

  @Override
  public String name() {
    return "PUSH";
  }

  @Override
  public DeliveryResult send(Message message) {
    if (message.recipient() == null || !message.recipient().startsWith("ExponentPushToken")) {
      return DeliveryResult.skipped("No Expo push token registered");
    }
    try {
      client
          .post()
          .contentType(MediaType.APPLICATION_JSON)
          .body(
              Map.of(
                  "to", message.recipient(),
                  "title", message.subject(),
                  "body", message.body(),
                  "sound", "default",
                  "data", message.data() == null ? Map.of() : message.data()))
          .retrieve()
          .toBodilessEntity();
      return DeliveryResult.sent();
    } catch (RuntimeException e) {
      log.warn("Expo push to {} failed: {}", message.recipient(), e.getMessage());
      return DeliveryResult.failed(e.getMessage());
    }
  }

  /** Routes used by deep links. */
  public static List<String> routes() {
    return List.of("/bookings", "/classes", "/membership", "/notifications");
  }
}
