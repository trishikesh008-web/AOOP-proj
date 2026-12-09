package com.slotsnap.booking.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import java.time.Instant;

/** Published interface the payments context uses to confirm or fail a booking. */
public interface BookingPaymentPort {

  PaymentTarget details(BookingId bookingId);

  /** PENDING_PAYMENT -> CONFIRMED and, for classes, creates the enrollment. */
  void confirmPayment(BookingId bookingId);

  /** Leaves the booking pending but records the failure for the reconciliation job. */
  void markPaymentFailed(BookingId bookingId, String reason);

  /** Booking state relevant to a payment attempt. */
  record PaymentTarget(
      BookingId bookingId,
      MemberId memberId,
      Money amount,
      String status,
      String kind,
      ClassId classId,
      Instant slotStart,
      String reference,
      String title,
      JsonNode priceBreakdown,
      Money refundAmount) {}
}
