package com.slotsnap.payments.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slotsnap.booking.api.BookingPaymentPort;
import com.slotsnap.payments.api.PaymentGateway;
import com.slotsnap.payments.api.PaymentPort;
import com.slotsnap.payments.api.PaymentView;
import com.slotsnap.payments.domain.PaymentDeclinedException;
import com.slotsnap.payments.domain.PaymentStatus;
import com.slotsnap.payments.domain.events.PaymentFailed;
import com.slotsnap.payments.domain.events.PaymentSucceeded;
import com.slotsnap.payments.domain.events.RefundProcessed;
import com.slotsnap.payments.infra.FakeGateway;
import com.slotsnap.payments.infra.PaymentEntity;
import com.slotsnap.payments.infra.PaymentRepository;
import com.slotsnap.payments.infra.RefundEntity;
import com.slotsnap.payments.infra.RefundRepository;
import com.slotsnap.payments.infra.SavedPaymentMethodEntity;
import com.slotsnap.payments.infra.SavedPaymentMethodRepository;
import com.slotsnap.payments.infra.WebhookEventEntity;
import com.slotsnap.payments.infra.WebhookEventRepository;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.Contracts;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.PaymentId;
import com.slotsnap.shared.domain.RefundId;
import com.slotsnap.shared.domain.SubscriptionId;
import com.slotsnap.shared.outbox.OutboxWriter;
import com.slotsnap.shared.web.NotAuthenticatedException;
import com.slotsnap.shared.web.NotFoundException;
import com.slotsnap.shared.web.UnprocessableRequestException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Payments context application service: creates gateway orders, verifies and captures payments,
 * confirms bookings, executes refunds, handles gateway webhooks idempotently, and reconciles
 * bookings with payments so the two can never drift.
 */
@Service
public class PaymentService implements PaymentPort {

  private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

  private final PaymentRepository payments;
  private final RefundRepository refunds;
  private final WebhookEventRepository webhooks;
  private final SavedPaymentMethodRepository savedMethods;
  private final BookingPaymentPort bookingPort;
  private final PaymentGateway gateway;
  private final OutboxWriter outbox;
  private final ObjectMapper objectMapper;
  private final boolean jobsEnabled;
  private final String webhookSecret;

  public PaymentService(
      PaymentRepository payments,
      RefundRepository refunds,
      WebhookEventRepository webhooks,
      SavedPaymentMethodRepository savedMethods,
      BookingPaymentPort bookingPort,
      PaymentGateway gateway,
      OutboxWriter outbox,
      ObjectMapper objectMapper,
      com.slotsnap.config.AppProperties properties,
      @Value("${app.jobs.enabled:true}") boolean jobsEnabled) {
    this.payments = payments;
    this.refunds = refunds;
    this.webhooks = webhooks;
    this.savedMethods = savedMethods;
    this.bookingPort = bookingPort;
    this.gateway = gateway;
    this.outbox = outbox;
    this.objectMapper = objectMapper;
    this.jobsEnabled = jobsEnabled;
    this.webhookSecret = properties.razorpay().webhookSecret();
  }

  // ------------------------------------------------------------------ bookings ----

  /** Starts a payment for a pending booking and returns the gateway order for checkout. */
  @Transactional
  public PaymentView initiateBookingPayment(
      BookingId bookingId, MemberId memberId, String idempotencyKey) {
    if (idempotencyKey != null) {
      Optional<PaymentEntity> replay =
          payments.findByMemberIdAndIdempotencyKey(memberId.value(), idempotencyKey);
      if (replay.isPresent()) {
        return view(replay.get(), null, null);
      }
    }
    BookingPaymentPort.PaymentTarget target = bookingPort.details(bookingId);
    Contracts.require(target.memberId().equals(memberId), "BOOKING_NOT_FOUND", "Booking not found");
    Contracts.require(
        "PENDING_PAYMENT".equals(target.status()),
        "BOOKING_NOT_PAYABLE",
        "This booking is not awaiting payment (status " + target.status() + ")");
    Contracts.require(
        target.amount().isPositive(), "NOTHING_TO_PAY", "This booking has nothing to pay");

    PaymentGateway.OrderResult order =
        gateway.createOrder(
            new PaymentGateway.OrderRequest(
                memberId, target.amount(), target.reference(), "SlotSnap " + target.kind()));
    PaymentEntity payment = new PaymentEntity();
    payment.setBookingId(bookingId.value());
    payment.setMemberId(memberId.value());
    payment.setPurpose("BOOKING");
    payment.setGateway(gateway.name());
    payment.setOrderId(order.orderId());
    payment.setAmount(target.amount().amount());
    payment.setIdempotencyKey(idempotencyKey);
    payments.save(payment);
    return view(payment, order.mockPaymentId(), order.testSignature());
  }

  /** Verifies the checkout signature, captures the payment and confirms the booking. */
  @Transactional
  public PaymentView confirm(
      PaymentId paymentId, MemberId actor, String gatewayPaymentId, String signature) {
    PaymentEntity payment = requirePayment(paymentId);
    Contracts.require(
        payment.getMemberId().equals(actor.value()), "PAYMENT_NOT_FOUND", "Payment not found");
    if (payment.getStatus() == PaymentStatus.CAPTURED) {
      return view(payment, null, null);
    }
    Contracts.require(
        payment.getStatus() == PaymentStatus.CREATED
            || payment.getStatus() == PaymentStatus.AUTHORIZED,
        "PAYMENT_NOT_CONFIRMABLE",
        "Payment is already " + payment.getStatus());
    boolean verified =
        gateway.verifyPayment(
            new PaymentGateway.VerifyRequest(payment.getOrderId(), gatewayPaymentId, signature));
    if (!verified) {
      payment.setStatus(PaymentStatus.FAILED);
      payment.setFailureReason("Signature verification failed");
      payment.setGatewayPaymentId(gatewayPaymentId);
      payment.setSignature(signature);
      payments.save(payment);
      if (payment.getBookingId() != null) {
        outbox.append(
            PaymentFailed.now(
                paymentId,
                BookingId.of(payment.getBookingId()),
                MemberId.of(payment.getMemberId()),
                "Signature verification failed"),
            "payment",
            payment.getId());
      }
      throw new PaymentDeclinedException("The payment signature could not be verified");
    }
    captureAndConfirm(payment, gatewayPaymentId, signature);
    return view(payment, null, null);
  }

  private void captureAndConfirm(PaymentEntity payment, String gatewayPaymentId, String signature) {
    payment.setStatus(PaymentStatus.CAPTURED);
    payment.setCapturedAt(Instant.now());
    payment.setGatewayPaymentId(gatewayPaymentId);
    payment.setSignature(signature);
    payments.save(payment);
    if ("BOOKING".equals(payment.getPurpose()) && payment.getBookingId() != null) {
      BookingId bookingId = BookingId.of(payment.getBookingId());
      bookingPort.confirmPayment(bookingId);
      String reference = bookingReference(payment);
      outbox.append(
          PaymentSucceeded.now(
              PaymentId.of(payment.getId()),
              bookingId,
              MemberId.of(payment.getMemberId()),
              Money.of(payment.getAmount()),
              reference),
          "payment",
          payment.getId());
    }
    log.info(
        "Captured payment {} ({}) for {}", payment.getId(), gateway.name(), payment.getAmount());
  }

  private String bookingReference(PaymentEntity payment) {
    try {
      return bookingPort.details(BookingId.of(payment.getBookingId())).reference();
    } catch (RuntimeException e) {
      return payment.getOrderId();
    }
  }

  // --------------------------------------------------------------- memberships ----

  @Override
  @Transactional
  public PaymentReceipt chargeMembership(
      MemberId memberId,
      SubscriptionId subscriptionId,
      Money amount,
      String description,
      String idempotencyKey) {
    if (idempotencyKey != null) {
      Optional<PaymentEntity> replay =
          payments.findByMemberIdAndIdempotencyKey(memberId.value(), idempotencyKey);
      if (replay.isPresent()) {
        return new PaymentReceipt(
            PaymentId.of(replay.get().getId()),
            replay.get().getGateway(),
            replay.get().getStatus().name());
      }
    }
    Contracts.require(amount.isPositive(), "NOTHING_TO_PAY", "Nothing to charge");
    PaymentGateway.OrderResult order;
    SavedPaymentMethodEntity saved = savedMethods.findByMemberId(memberId.value()).orElse(null);
    if (saved != null) {
      order = gateway.autoCharge(saved.getToken(), amount, description);
    } else {
      order = null;
    }
    if (order == null && gateway instanceof FakeGateway) {
      order =
          gateway.createOrder(
              new PaymentGateway.OrderRequest(memberId, amount, "membership", description));
    }
    if (order == null) {
      throw new UnprocessableRequestException(
          "PAYMENT_METHOD_REQUIRED",
          "Add a saved payment method before purchasing a membership with this gateway");
    }
    PaymentEntity payment = new PaymentEntity();
    payment.setSubscriptionId(subscriptionId.value());
    payment.setMemberId(memberId.value());
    payment.setPurpose("MEMBERSHIP");
    payment.setGateway(gateway.name());
    payment.setOrderId(order.orderId());
    payment.setAmount(amount.amount());
    payment.setIdempotencyKey(idempotencyKey);
    payments.save(payment);
    boolean verified =
        gateway.verifyPayment(
            new PaymentGateway.VerifyRequest(
                order.orderId(), order.mockPaymentId(), order.testSignature()));
    if (!verified) {
      payment.setStatus(PaymentStatus.FAILED);
      payment.setFailureReason("Membership charge could not be verified");
      payments.save(payment);
      throw new PaymentDeclinedException("Membership payment could not be completed");
    }
    payment.setStatus(PaymentStatus.CAPTURED);
    payment.setCapturedAt(Instant.now());
    payment.setGatewayPaymentId(order.mockPaymentId());
    payment.setSignature(order.testSignature());
    payments.save(payment);
    return new PaymentReceipt(PaymentId.of(payment.getId()), gateway.name(), "CAPTURED");
  }

  // ------------------------------------------------------------------- refunds ----

  /** Refunds a captured booking payment (idempotent per booking). */
  @Transactional
  public Optional<RefundEntity> refundForBooking(BookingId bookingId, Money amount, String reason) {
    if (!amount.isPositive()) {
      return Optional.empty();
    }
    if (refunds.existsByBookingIdAndStatus(bookingId.value(), "PROCESSED")) {
      return Optional.empty();
    }
    PaymentEntity payment =
        payments
            .findFirstByBookingIdAndStatusOrderByCreatedAtDesc(
                bookingId.value(), PaymentStatus.CAPTURED)
            .orElse(null);
    if (payment == null) {
      log.info("No captured payment to refund for booking {}", bookingId);
      return Optional.empty();
    }
    Money refundable = amount.min(Money.of(payment.getAmount()));
    PaymentGateway.RefundResult result =
        gateway.refund(
            new PaymentGateway.RefundCommand(
                PaymentId.of(payment.getId()), payment.getGatewayPaymentId(), refundable, reason));
    RefundEntity refund = new RefundEntity();
    refund.setPaymentId(payment.getId());
    refund.setBookingId(bookingId.value());
    refund.setAmount(refundable.amount());
    refund.setReason(reason);
    refund.setStatus("PROCESSED");
    refund.setGatewayRefundId(result.refundId());
    refund.setProcessedAt(Instant.now());
    refunds.save(refund);
    if (refundable.compareTo(Money.of(payment.getAmount())) >= 0) {
      payment.setStatus(PaymentStatus.REFUNDED);
      payments.save(payment);
    }
    outbox.append(
        RefundProcessed.now(
            RefundId.of(refund.getId()),
            bookingId,
            MemberId.of(payment.getMemberId()),
            refundable,
            result.status()),
        "payment",
        payment.getId());
    log.info("Refunded {} for booking {} ({})", refundable, bookingId, result.refundId());
    return Optional.of(refund);
  }

  /** Charges an extra amount with a saved method; returns false when unsupported/unavailable. */
  @Transactional
  public boolean tryAutoCharge(
      BookingId bookingId, MemberId memberId, Money amount, String description) {
    if (!amount.isPositive()) {
      return true;
    }
    BookingPaymentPort.PaymentTarget target = bookingPort.details(bookingId);
    SavedPaymentMethodEntity saved = savedMethods.findByMemberId(memberId.value()).orElse(null);
    if (saved == null) {
      return false;
    }
    PaymentGateway.OrderResult order = gateway.autoCharge(saved.getToken(), amount, description);
    if (order == null) {
      return false;
    }
    boolean verified =
        gateway.verifyPayment(
            new PaymentGateway.VerifyRequest(
                order.orderId(), order.mockPaymentId(), order.testSignature()));
    if (!verified) {
      return false;
    }
    PaymentEntity payment = new PaymentEntity();
    payment.setBookingId(bookingId.value());
    payment.setMemberId(target.memberId().value());
    payment.setPurpose("BOOKING");
    payment.setGateway(gateway.name());
    payment.setOrderId(order.orderId());
    payment.setAmount(amount.amount());
    payments.save(payment);
    captureAndConfirm(payment, order.mockPaymentId(), order.testSignature());
    return true;
  }

  // ------------------------------------------------------------------ webhooks ----

  /**
   * Handles a Razorpay webhook: verifies the signature, stores the event once, then applies it.
   * Replayed webhooks are ignored, so payment and booking state stay consistent.
   */
  @Transactional
  public void handleRazorpayWebhook(String rawBody, String signature, String eventId) {
    if (!com.slotsnap.payments.infra.RazorpayGateway.verifyWebhook(
        rawBody, signature, webhookSecret)) {
      throw new NotAuthenticatedException("Invalid webhook signature");
    }
    String id = eventId == null || eventId.isBlank() ? "body-" + rawBody.hashCode() : eventId;
    if (webhooks.findByGatewayAndEventId("RAZORPAY", id).isPresent()) {
      log.info("Duplicate Razorpay webhook {} ignored", id);
      return;
    }
    JsonNode node;
    try {
      node = objectMapper.readTree(rawBody);
    } catch (Exception e) {
      throw new UnprocessableRequestException("INVALID_WEBHOOK", "Webhook body is not valid JSON");
    }
    WebhookEventEntity event = new WebhookEventEntity();
    event.setGateway("RAZORPAY");
    event.setEventId(id);
    event.setPayload(node);
    event.setSignature(signature);
    webhooks.save(event);
    applyWebhook(node);
    event.setProcessedAt(Instant.now());
    webhooks.save(event);
  }

  private void applyWebhook(JsonNode node) {
    String type = node.path("event").asText();
    JsonNode entity = node.path("payload").path("payment").path("entity");
    String orderId = entity.path("order_id").asText(null);
    String paymentId = entity.path("id").asText(null);
    if (orderId == null) {
      return;
    }
    PaymentEntity payment = payments.findByGatewayAndOrderId("RAZORPAY", orderId).orElse(null);
    if (payment == null) {
      log.warn("Webhook for unknown order {}", orderId);
      return;
    }
    switch (type) {
      case "payment.captured", "order.paid" -> {
        if (payment.getStatus() != PaymentStatus.CAPTURED) {
          captureAndConfirm(payment, paymentId, null);
        }
      }
      case "payment.failed" -> {
        payment.setStatus(PaymentStatus.FAILED);
        payment.setFailureReason(entity.path("error_description").asText("Payment failed"));
        payments.save(payment);
        if (payment.getBookingId() != null) {
          outbox.append(
              PaymentFailed.now(
                  PaymentId.of(payment.getId()),
                  BookingId.of(payment.getBookingId()),
                  MemberId.of(payment.getMemberId()),
                  payment.getFailureReason()),
              "payment",
              payment.getId());
        }
      }
      default -> log.debug("Ignoring Razorpay event {}", type);
    }
  }

  // --------------------------------------------------------------- saved method ----

  @Transactional
  public void saveMethod(MemberId memberId, String token, String brand, String last4) {
    SavedPaymentMethodEntity entity =
        savedMethods.findByMemberId(memberId.value()).orElseGet(SavedPaymentMethodEntity::new);
    entity.setMemberId(memberId.value());
    entity.setGateway(gateway.name());
    entity.setToken(token);
    entity.setBrand(brand);
    entity.setLast4(last4);
    savedMethods.save(entity);
  }

  public Optional<SavedPaymentMethodEntity> savedMethod(MemberId memberId) {
    return savedMethods.findByMemberId(memberId.value());
  }

  public void removeMethod(MemberId memberId) {
    savedMethods.findByMemberId(memberId.value()).ifPresent(savedMethods::delete);
  }

  public boolean hasSavedMethod(MemberId memberId) {
    return savedMethods.findByMemberId(memberId.value()).isPresent();
  }

  // ------------------------------------------------------------------ queries ----

  public List<PaymentEntity> paymentsFor(BookingId bookingId, MemberId memberId, boolean admin) {
    BookingPaymentPort.PaymentTarget target = bookingPort.details(bookingId);
    if (!admin) {
      Contracts.require(
          target.memberId().equals(memberId), "BOOKING_NOT_FOUND", "Booking not found");
    }
    return payments.findByBookingIdOrderByCreatedAtDesc(bookingId.value());
  }

  public List<RefundEntity> refundsFor(BookingId bookingId) {
    return refunds.findByBookingId(bookingId.value());
  }

  public Optional<PaymentEntity> capturedPayment(BookingId bookingId) {
    return payments.findFirstByBookingIdAndStatusOrderByCreatedAtDesc(
        bookingId.value(), PaymentStatus.CAPTURED);
  }

  public PaymentEntity requirePayment(PaymentId paymentId) {
    return payments
        .findById(paymentId.value())
        .orElseThrow(
            () ->
                new NotFoundException("PAYMENT_NOT_FOUND", "Payment " + paymentId + " not found"));
  }

  // ------------------------------------------------------------- reconciliation ----

  /**
   * Repairs drift: confirms paid bookings that are still pending, and refunds payments attached to
   * bookings that were cancelled before the payment landed.
   */
  @Scheduled(fixedDelayString = "${app.jobs.reconciliation-ms:120000}")
  @Transactional
  public void reconcile() {
    if (!jobsEnabled) {
      return;
    }
    for (PaymentEntity payment : payments.findByStatus(PaymentStatus.CAPTURED)) {
      if (!"BOOKING".equals(payment.getPurpose()) || payment.getBookingId() == null) {
        continue;
      }
      BookingId bookingId = BookingId.of(payment.getBookingId());
      BookingPaymentPort.PaymentTarget target;
      try {
        target = bookingPort.details(bookingId);
      } catch (RuntimeException e) {
        continue;
      }
      if ("PENDING_PAYMENT".equals(target.status())) {
        log.warn(
            "Reconciliation: booking {} is pending but payment {} captured; confirming",
            target.reference(),
            payment.getId());
        bookingPort.confirmPayment(bookingId);
      } else if ("CANCELLED".equals(target.status())
          && !refunds.existsByBookingIdAndStatus(bookingId.value(), "PROCESSED")) {
        Money refund = target.refundAmount().isPositive() ? target.refundAmount() : target.amount();
        log.warn(
            "Reconciliation: booking {} is cancelled but payment {} captured; refunding {}",
            target.reference(),
            payment.getId(),
            refund);
        refundForBooking(bookingId, refund, "Reconciliation refund");
      }
    }
  }

  private PaymentView view(PaymentEntity payment, String mockPaymentId, String testSignature) {
    return new PaymentView(
        PaymentId.of(payment.getId()),
        payment.getGateway(),
        payment.getOrderId(),
        payment.getStatus().name(),
        Money.of(payment.getAmount()),
        payment.getPurpose(),
        payment.getCreatedAt(),
        mockPaymentId,
        testSignature);
  }
}
