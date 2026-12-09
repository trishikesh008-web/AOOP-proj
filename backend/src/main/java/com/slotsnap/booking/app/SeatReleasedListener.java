package com.slotsnap.booking.app;

import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.EventEnvelope;
import com.slotsnap.shared.outbox.DomainEventHandler;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Observer listener: a released seat triggers promotion of the next waitlisted member.
 *
 * <p>It is registered as a {@link DomainEventHandler}, so publishers do not know it exists and it
 * is retried (and deduplicated) by the outbox relay.
 */
@Component
public class SeatReleasedListener implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(SeatReleasedListener.class);

  private final PromotionService promotionService;

  public SeatReleasedListener(PromotionService promotionService) {
    this.promotionService = promotionService;
  }

  @Override
  public String consumerName() {
    return "waitlist-promotion";
  }

  @Override
  public boolean supports(String eventType) {
    return "seat.released".equals(eventType);
  }

  @Override
  public void handle(EventEnvelope event) {
    String classId = event.payload().path("classId").path("value").asText(null);
    if (classId == null) {
      return;
    }
    promotionService
        .promoteNext(ClassId.of(UUID.fromString(classId)))
        .ifPresentOrElse(
            booking ->
                log.info(
                    "Waitlist promotion created booking {} for class {}",
                    booking.getReference(),
                    classId),
            () -> log.debug("No eligible waitlisted member for class {}", classId));
  }
}
