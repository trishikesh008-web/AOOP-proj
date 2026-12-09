package com.slotsnap.booking.app;

import com.slotsnap.booking.domain.BookingStatus;
import com.slotsnap.booking.infra.BookingEntity;
import com.slotsnap.booking.infra.BookingRepository;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.EventEnvelope;
import com.slotsnap.shared.outbox.DomainEventHandler;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Observer listener: when a class is cancelled, every active booking is cancelled and refunded. */
@Component
public class ClassCancelledListener implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(ClassCancelledListener.class);
  private static final Set<BookingStatus> ACTIVE =
      Set.of(BookingStatus.REQUESTED, BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED);

  private final BookingRepository bookings;
  private final BookingService bookingService;

  public ClassCancelledListener(BookingRepository bookings, BookingService bookingService) {
    this.bookings = bookings;
    this.bookingService = bookingService;
  }

  @Override
  public String consumerName() {
    return "class-cancellation";
  }

  @Override
  public boolean supports(String eventType) {
    return "class.cancelled".equals(eventType);
  }

  @Override
  public void handle(EventEnvelope event) {
    String classId = event.payload().path("classId").path("value").asText(null);
    String title = event.payload().path("title").asText("class");
    if (classId == null) {
      return;
    }
    for (BookingEntity booking : bookings.findActiveForClass(UUID.fromString(classId))) {
      if (ACTIVE.contains(booking.getStatus())) {
        bookingService.cancelForClassCancellation(BookingId.of(booking.getId()), title);
        log.info(
            "Cancelled booking {} because class {} was cancelled", booking.getReference(), classId);
      }
    }
    // The class itself is cancelled; the ClassSeats port is only used for live classes.
    log.debug("Processed cancellation of class {}", ClassId.of(UUID.fromString(classId)));
  }
}
