package com.slotsnap.payments.web;

import com.slotsnap.payments.app.PaymentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Razorpay webhook receiver. The raw body is verified against the signature header before anything
 * is parsed, and duplicate event ids are ignored.
 */
@RestController
@RequestMapping("/api/payments/webhook")
public class WebhookController {

  private final PaymentService payments;

  public WebhookController(PaymentService payments) {
    this.payments = payments;
  }

  @PostMapping("/razorpay")
  public ResponseEntity<Void> razorpay(
      @RequestBody String rawBody,
      @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
      @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId) {
    payments.handleRazorpayWebhook(rawBody, signature, eventId);
    return ResponseEntity.ok().build();
  }
}
