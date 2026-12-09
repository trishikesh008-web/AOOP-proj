package com.slotsnap.payments.web;

import com.slotsnap.identity.web.CurrentUser;
import com.slotsnap.payments.api.PaymentView;
import com.slotsnap.payments.app.PaymentService;
import com.slotsnap.payments.app.ReceiptService;
import com.slotsnap.payments.infra.PaymentEntity;
import com.slotsnap.payments.infra.RefundEntity;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.PaymentId;
import com.slotsnap.shared.web.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Payment initiation, confirmation, payment history, saved methods and PDF receipts. */
@RestController
@RequestMapping("/api")
public class PaymentController {

  private final PaymentService payments;
  private final ReceiptService receipts;

  public PaymentController(PaymentService payments, ReceiptService receipts) {
    this.payments = payments;
    this.receipts = receipts;
  }

  @PostMapping("/bookings/{bookingId}/payments")
  public PaymentView initiate(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable String bookingId,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return payments.initiateBookingPayment(
        BookingId.parse(bookingId), memberId(user), idempotencyKey);
  }

  @PostMapping("/payments/{paymentId}/confirm")
  public PaymentView confirm(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable String paymentId,
      @Valid @RequestBody ConfirmRequest request) {
    return payments.confirm(
        PaymentId.parse(paymentId),
        memberId(user),
        request.gatewayPaymentId(),
        request.signature());
  }

  @GetMapping("/bookings/{bookingId}/payments")
  public Map<String, Object> list(
      @AuthenticationPrincipal CurrentUser user, @PathVariable String bookingId) {
    List<PaymentEntity> rows =
        payments.paymentsFor(
            BookingId.parse(bookingId), memberId(user), user.role().name().equals("ADMIN"));
    List<RefundEntity> refunds = payments.refundsFor(BookingId.parse(bookingId));
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("payments", rows.stream().map(PaymentController::view).toList());
    response.put("refunds", refunds.stream().map(PaymentController::view).toList());
    return response;
  }

  @GetMapping("/bookings/{bookingId}/receipt.pdf")
  public ResponseEntity<byte[]> receipt(
      @AuthenticationPrincipal CurrentUser user, @PathVariable String bookingId) {
    BookingId id = BookingId.parse(bookingId);
    byte[] pdf = receipts.render(id, memberId(user), user.role().name().equals("ADMIN"));
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"slotsnap-receipt.pdf\"")
        .contentType(MediaType.APPLICATION_PDF)
        .body(pdf);
  }

  @GetMapping("/me/payment-methods")
  public List<Map<String, Object>> methods(@AuthenticationPrincipal CurrentUser user) {
    return payments
        .savedMethod(memberId(user))
        .map(
            method ->
                List.of(
                    Map.<String, Object>of(
                        "brand", method.getBrand(),
                        "last4", method.getLast4(),
                        "gateway", method.getGateway())))
        .orElse(List.of());
  }

  @PostMapping("/me/payment-methods")
  public void saveMethod(
      @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody SaveMethodRequest request) {
    payments.saveMethod(memberId(user), request.token(), request.brand(), request.last4());
  }

  @DeleteMapping("/me/payment-methods")
  public void removeMethod(@AuthenticationPrincipal CurrentUser user) {
    payments.removeMethod(memberId(user));
  }

  private MemberId memberId(CurrentUser user) {
    if (user.memberId() == null) {
      throw new NotFoundException("MEMBER_NOT_FOUND", "This account has no member profile");
    }
    return MemberId.of(user.memberId());
  }

  private static Map<String, Object> view(PaymentEntity payment) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("id", payment.getId());
    map.put("purpose", payment.getPurpose());
    map.put("gateway", payment.getGateway());
    map.put("status", payment.getStatus().name());
    map.put("amount", payment.getAmount());
    map.put("orderId", payment.getOrderId());
    map.put("createdAt", payment.getCreatedAt());
    map.put("capturedAt", payment.getCapturedAt());
    return map;
  }

  private static Map<String, Object> view(RefundEntity refund) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("id", refund.getId());
    map.put("amount", refund.getAmount());
    map.put("status", refund.getStatus());
    map.put("reason", refund.getReason());
    map.put("createdAt", refund.getCreatedAt());
    return map;
  }

  /** Payment confirmation payload from Razorpay checkout (or the Fake gateway). */
  public record ConfirmRequest(@NotBlank String gatewayPaymentId, @NotBlank String signature) {}

  /** Saved method payload (tokenised, no PAN is ever stored). */
  public record SaveMethodRequest(
      @NotBlank @Size(max = 120) String token,
      @NotBlank String brand,
      @Pattern(regexp = "\\d{4}", message = "last4 must be exactly four digits") String last4) {}
}
