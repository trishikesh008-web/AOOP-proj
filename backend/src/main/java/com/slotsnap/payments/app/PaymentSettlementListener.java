package com.slotsnap.payments.app;

import com.slotsnap.booking.api.BookingPaymentPort;
import com.slotsnap.payments.domain.events.PaymentDue;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.EventEnvelope;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.outbox.DomainEventHandler;
import com.slotsnap.shared.outbox.OutboxWriter;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Observer listener that settles money movements triggered by booking events: refunds on
 * cancellation, difference charges/refunds on reschedule, and one-tap charges when a waitlisted
 * member with a saved method is promoted.
 */
@Component
public class PaymentSettlementListener implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(PaymentSettlementListener.class);

  private final PaymentService paymentService;
  private final BookingPaymentPort bookingPort;
  private final OutboxWriter outbox;

  public PaymentSettlementListener(
      PaymentService paymentService, BookingPaymentPort bookingPort, OutboxWriter outbox) {
    this.paymentService = paymentService;
    this.bookingPort = bookingPort;
    this.outbox = outbox;
  }

  @Override
  public String consumerName() {
    return "payment-settlement";
  }

  @Override
  public boolean supports(String eventType) {
    return "booking.cancelled".equals(eventType)
        || "booking.rescheduled".equals(eventType)
        || "waitlist.promoted".equals(eventType);
  }

  @Override
  public void handle(EventEnvelope event) {
    String bookingIdText = event.payload().path("bookingId").path("value").asText(null);
    if (bookingIdText == null) {
      return;
    }
    BookingId bookingId = BookingId.of(UUID.fromString(bookingIdText));
    switch (event.eventType()) {
      case "booking.cancelled" -> {
        Money refund = money(event, "refundAmount");
        if (refund.isPositive()) {
          paymentService.refundForBooking(
              bookingId, refund, event.payload().path("reason").asText("Booking cancelled"));
        }
      }
      case "booking.rescheduled" -> settleDifference(bookingId, event);
      case "waitlist.promoted" -> {
        boolean confirmed = event.payload().path("confirmed").asBoolean(false);
        if (confirmed) {
          return;
        }
        MemberId memberId =
            MemberId.of(UUID.fromString(event.payload().path("memberId").path("value").asText()));
        Money amount = bookingPort.details(bookingId).amount();
        boolean charged =
            paymentService.tryAutoCharge(bookingId, memberId, amount, "Waitlist promotion payment");
        if (!charged) {
          log.info(
              "Promotion hold for booking {} awaits member payment (no saved method)", bookingId);
        }
      }
      default -> {
        // not a settlement event
      }
    }
  }

  private void settleDifference(BookingId bookingId, EventEnvelope event) {
    Money difference = money(event, "difference");
    if (difference.isZero()) {
      return;
    }
    if (difference.amount().signum() > 0) {
      MemberId memberId =
          MemberId.of(UUID.fromString(event.payload().path("memberId").path("value").asText()));
      boolean charged =
          paymentService.tryAutoCharge(bookingId, memberId, difference, "Reschedule difference");
      if (!charged) {
        outbox.append(
            PaymentDue.now(bookingId, memberId, difference, "Reschedule price difference"),
            "payment",
            bookingId.value());
      }
      return;
    }
    Money refund = Money.of(difference.amount().abs());
    paymentService.refundForBooking(bookingId, refund, "Reschedule difference refund");
  }

  private static Money money(EventEnvelope event, String field) {
    var node = event.payload().path(field);
    if (node.isMissingNode() || node.isNull()) {
      return Money.ZERO;
    }
    return Money.of(node.path("amount").decimalValue());
  }
}
