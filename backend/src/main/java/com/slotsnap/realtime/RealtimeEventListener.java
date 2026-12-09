package com.slotsnap.realtime;

import com.slotsnap.membership.api.MemberDirectory;
import com.slotsnap.membership.api.MemberSnapshot;
import com.slotsnap.shared.domain.EventEnvelope;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.outbox.DomainEventHandler;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Observer listener that pushes domain events to connected browsers.
 *
 * <p>Availability events are global and carry no personal data; booking and waitlist events are
 * delivered only to the owning member. This keeps live updates working without a second channel.
 */
@Component
public class RealtimeEventListener implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(RealtimeEventListener.class);

  private static final Set<String> PUBLIC_EVENTS =
      Set.of("seat.released", "slot.released", "class.cancelled");

  private static final Set<String> MEMBER_EVENTS =
      Set.of(
          "booking.requested",
          "booking.confirmed",
          "booking.cancelled",
          "booking.expired",
          "waitlist.joined",
          "waitlist.left",
          "waitlist.promoted");

  private final SseHub hub;
  private final MemberDirectory members;

  public RealtimeEventListener(SseHub hub, MemberDirectory members) {
    this.hub = hub;
    this.members = members;
  }

  @Override
  public String consumerName() {
    return "realtime";
  }

  @Override
  public boolean supports(String eventType) {
    return PUBLIC_EVENTS.contains(eventType) || MEMBER_EVENTS.contains(eventType);
  }

  @Override
  public void handle(EventEnvelope event) {
    try {
      if (PUBLIC_EVENTS.contains(event.eventType())) {
        hub.broadcast(event.eventType(), event.payload());
        return;
      }
      String memberId = event.payload().path("memberId").path("value").asText(null);
      if (memberId == null) {
        return;
      }
      MemberSnapshot member = members.require(MemberId.of(UUID.fromString(memberId)));
      hub.sendTo(member.userId().value(), event.eventType(), event.payload());
    } catch (RuntimeException e) {
      // Live updates are best-effort; never fail the outbox delivery because nobody is listening.
      log.debug("SSE push skipped for {}: {}", event.eventType(), e.getMessage());
    }
  }
}
