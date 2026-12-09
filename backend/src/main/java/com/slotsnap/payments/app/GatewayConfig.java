package com.slotsnap.payments.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.slotsnap.config.AppProperties;
import com.slotsnap.payments.api.PaymentGateway;
import com.slotsnap.payments.infra.FakeGateway;
import com.slotsnap.payments.infra.RazorpayGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chooses the payment gateway at startup.
 *
 * <p>Razorpay is only selected when {@code app.demo.gateway=RAZORPAY} and real test keys are
 * present. Otherwise the deterministic Fake gateway is used, which behaves identically for the
 * whole booking/refund flow (sandbox mode).
 */
@Configuration
public class GatewayConfig {

  private static final Logger log = LoggerFactory.getLogger(GatewayConfig.class);

  @Bean
  public PaymentGateway paymentGateway(AppProperties properties, ObjectMapper objectMapper) {
    AppProperties.Razorpay razorpay = properties.razorpay();
    boolean wantsRazorpay = "RAZORPAY".equalsIgnoreCase(properties.demo().gateway());
    boolean hasKeys =
        razorpay.keyId() != null
            && !razorpay.keyId().isBlank()
            && razorpay.keySecret() != null
            && !razorpay.keySecret().isBlank();
    if (wantsRazorpay && hasKeys) {
      log.info("Payment gateway: Razorpay (test mode)");
      return new RazorpayGateway(
          razorpay.keyId(), razorpay.keySecret(), razorpay.baseUrl(), objectMapper);
    }
    if (wantsRazorpay) {
      log.warn(
          "RAZORPAY requested but RAZORPAY_KEY_ID / RAZORPAY_KEY_SECRET are not set; "
              + "falling back to the Fake gateway (sandbox mode)");
    } else {
      log.info("Payment gateway: Fake (deterministic sandbox)");
    }
    return new FakeGateway(razorpay.keySecret());
  }
}
