package com.slotsnap.notification.app;

import com.slotsnap.notification.domain.NotificationChannel;
import org.springframework.stereotype.Component;

/** In-app channel: the persisted notification row is the delivery, so sending is a no-op. */
@Component
public class InAppChannel implements NotificationChannel {

  @Override
  public String name() {
    return "IN_APP";
  }

  @Override
  public DeliveryResult send(Message message) {
    return DeliveryResult.sent();
  }
}
