package com.slotsnap.booking.app;

import com.slotsnap.booking.domain.BookingStatus;
import com.slotsnap.booking.domain.events.WaitlistPromoted;
import com.slotsnap.booking.infra.BookingEntity;
import com.slotsnap.booking.infra.BookingRepository;
import com.slotsnap.booking.infra.WaitlistEntryEntity;
import com.slotsnap.booking.infra.WaitlistRepository;
import com.slotsnap.config.AppProperties;
import com.slotsnap.facility.api.ClassSeats;
import com.slotsnap.facility.api.ClassSnapshot;
import com.slotsnap.facility.api.FacilityCatalog;
import com.slotsnap.membership.api.MembershipEntitlements;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.outbox.OutboxWriter;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Promotes the first eligible waitlisted member when a seat is released.
 *
 * <p>Eligibility is re-checked at promotion time: an expired membership, a class outside the
 * member's booking window, a class that already started, or a clashing booking causes the entry to
 * be marked {@code SKIPPED} and the next person is considered. Promoted members with a free credit
 * are confirmed instantly; otherwise a 15-minute payment hold is created and the seat returns to
 * the queue when it lapses.
 */
@Service
public class PromotionService {

  private static final Logger log = LoggerFactory.getLogger(PromotionService.class);

  private final WaitlistRepository waitlist;
  private final BookingRepository bookings;
  private final FacilityCatalog facility;
  private final ClassSeats seats;
  private final MembershipEntitlements entitlements;
  private final BookingService bookingService;
  private final OutboxWriter outbox;
  private final JdbcTemplate jdbc;
  private final AppProperties properties;

  public PromotionService(
      WaitlistRepository waitlist,
      BookingRepository bookings,
      FacilityCatalog facility,
      ClassSeats seats,
      MembershipEntitlements entitlements,
      BookingService bookingService,
      OutboxWriter outbox,
      JdbcTemplate jdbc,
      AppProperties properties) {
    this.waitlist = waitlist;
    this.bookings = bookings;
    this.facility = facility;
    this.seats = seats;
    this.entitlements = entitlements;
    this.bookingService = bookingService;
    this.outbox = outbox;
    this.jdbc = jdbc;
    this.properties = properties;
  }

  /** Attempts to promote one member for the class; returns the created booking if any. */
  @Transactional
  public Optional<BookingEntity> promoteNext(ClassId classId) {
    // Serialise promotions per class so two released seats never promote the same entry twice.
    jdbc.queryForList(
        "select id from fitness_class where id = ? for update", UUID.class, classId.value());
    ClassSnapshot snapshot = facility.fitnessClass(classId);
    Instant now = Instant.now();
    if (!"SCHEDULED".equals(snapshot.status()) || !snapshot.startsAt().isAfter(now)) {
      return Optional.empty();
    }
    List<WaitlistEntryEntity> waiting =
        waitlist.findByClassIdAndStatusOrderByPositionAsc(
            classId.value(), WaitlistEntryEntity.WAITING);
    for (WaitlistEntryEntity entry : waiting) {
      MemberId memberId = MemberId.of(entry.getMemberId());
      MembershipEntitlements.Entitlement entitlement = entitlements.entitlements(memberId);
      boolean overlaps =
          !bookings
              .findOverlapping(memberId.value(), snapshot.startsAt(), snapshot.endsAt())
              .isEmpty();
      boolean withinWindow =
          !snapshot.startsAt().isAfter(now.plus(entitlement.bookingWindowDays(), ChronoUnit.DAYS));
      if (!entitlement.active() || overlaps || !withinWindow) {
        entry.setStatus(WaitlistEntryEntity.SKIPPED);
        entry.setResolvedAt(now);
        int skippedPosition = entry.getPosition() == null ? 0 : entry.getPosition();
        entry.setPosition(null);
        waitlist.save(entry);
        compact(classId, skippedPosition);
        log.info(
            "Skipped waitlist entry {} for class {} (membership active={}, overlap={}, window={})",
            entry.getId(),
            classId,
            entitlement.active(),
            overlaps,
            withinWindow);
        continue;
      }
      if (!seats.claim(classId)) {
        return Optional.empty();
      }
      boolean useCredit = entitlement.creditBalance() > 0;
      Instant hold = now.plus(properties.booking().promotionHoldMinutes(), ChronoUnit.MINUTES);
      BookingEntity booking =
          bookingService.placeClassBooking(memberId, snapshot, entitlement, useCredit, hold);
      boolean confirmed = booking.getStatus() == BookingStatus.CONFIRMED;
      int promotedPosition = entry.getPosition() == null ? 0 : entry.getPosition();
      entry.setStatus(WaitlistEntryEntity.PROMOTED);
      entry.setPosition(null);
      entry.setPromotedBookingId(booking.getId());
      entry.setResolvedAt(now);
      waitlist.save(entry);
      compact(classId, promotedPosition);
      outbox.append(
          WaitlistPromoted.now(
              classId,
              memberId,
              BookingId.of(booking.getId()),
              confirmed,
              confirmed ? null : hold,
              snapshot.title()),
          "class",
          classId.value());
      log.info(
          "Promoted member {} for class {} (confirmed={}, booking={})",
          memberId,
          classId,
          confirmed,
          booking.getReference());
      return Optional.of(booking);
    }
    return Optional.empty();
  }

  private void compact(ClassId classId, int removedPosition) {
    if (removedPosition <= 0) {
      return;
    }
    jdbc.update(
        "update waitlist_entry set position = position - 1 "
            + "where class_id = ? and status = 'WAITING' and position > ?",
        classId.value(),
        removedPosition);
  }
}
