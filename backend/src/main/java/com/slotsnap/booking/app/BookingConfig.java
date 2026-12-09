package com.slotsnap.booking.app;

import com.slotsnap.booking.domain.RefundPolicy;
import com.slotsnap.config.AppProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the admin-configurable refund policy from {@code app.booking} settings. */
@Configuration
public class BookingConfig {

  @Bean
  public RefundPolicy refundPolicy(AppProperties properties) {
    return new RefundPolicy(
        properties.booking().cancellationFreeHours(),
        properties.booking().cancellationHalfRefundHours(),
        100,
        50);
  }
}
