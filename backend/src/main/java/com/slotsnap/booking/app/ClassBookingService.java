package com.slotsnap.booking.app;

import com.slotsnap.booking.domain.BookingStatus;
import com.slotsnap.booking.domain.JoinClassContract;
import com.slotsnap.booking.domain.events.WaitlistJoined;
import com.slotsnap.booking.domain.events.WaitlistLeft;
import com.slotsnap.booking.infra.BookingEntity;
import com.slotsnap.booking.infra.BookingRepository;
import com.slotsnap.booking.infra.EnrollmentRepository;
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
import com.slotsnap.shared.web.NotFoundException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Joining a class with seats or the waitlist, leaving the waitlist, and reading live waitlist
 * position. Pre/post-conditions are enforced through {@link JoinClassContract}.
 */
@Service
public class ClassBookingService {

  private static final Set<BookingStatus> ACTIVE =
      Set.of(BookingStatus.REQUESTED, BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED);

  private final BookingRepository bookings;
  private final EnrollmentRepository enrollments;
  private final WaitlistRepository waitlist;
  private final FacilityCatalog facility;
  private final ClassSeats seats;
  private final MembershipEntitlements entitlements;
  private final BookingService bookingService;
  private final OutboxWriter outbox;
  private final JdbcTemplate jdbc;
  private final AppProperties properties;

  public ClassBookingService(
      BookingRepository bookings,
      EnrollmentRepository enrollments,
      WaitlistRepository waitlist,
      FacilityCatalog facility,
      ClassSeats seats,
      MembershipEntitlements entitlements,
      BookingService bookingService,
      OutboxWriter outbox,
      JdbcTemplate jdbc,
      AppProperties properties) {
    this.bookings = bookings;
    this.enrollments = enrollments;
    this.waitlist = waitlist;
    this.facility = facility;
    this.seats = seats;
    this.entitlements = entitlements;
    this.bookingService = bookingService;
    this.outbox = outbox;
    this.jdbc = jdbc;
    this.properties = properties;
  }

  /** Joins a class: a seat when available, otherwise the FIFO waitlist. */
  @Transactional
  public JoinResult join(MemberId memberId, ClassId classId) {
    MembershipEntitlements.Entitlement entitlement = entitlements.entitlements(memberId);
    ClassSnapshot snapshot = facility.fitnessClass(classId);
    Instant now = Instant.now();

    boolean alreadyEnrolled =
        bookings
            .findByMemberIdAndClassIdAndStatusIn(memberId.value(), classId.value(), ACTIVE)
            .isPresent();
    WaitlistEntryEntity existingWait =
        waitlist.findByClassIdAndMemberId(classId.value(), memberId.value()).orElse(null);
    boolean alreadyWaitlisted =
        existingWait != null && WaitlistEntryEntity.WAITING.equals(existingWait.getStatus());
    if (alreadyWaitlisted) {
      return JoinResult.waitlisted(
          "You are already on the waitlist at position " + existingWait.getPosition(),
          existingWait.getPosition(),
          snapshot);
    }

    int activeBookings = (int) bookings.countActive(memberId.value());
    boolean overlaps =
        !bookings
            .findOverlapping(memberId.value(), snapshot.startsAt(), snapshot.endsAt())
            .isEmpty();
    boolean withinWindow =
        !snapshot.startsAt().isAfter(now.plus(entitlement.bookingWindowDays(), ChronoUnit.DAYS));

    JoinClassContract.preconditions(
        new JoinClassContract.JoinContext(
            memberId != null,
            entitlement.active(),
            entitlement.bookingWindowDays(),
            true,
            "CANCELLED".equals(snapshot.status()),
            !snapshot.startsAt().isAfter(now),
            withinWindow,
            alreadyEnrolled,
            alreadyWaitlisted,
            activeBookings,
            entitlement.maxActiveBookings(),
            overlaps));

    if (seats.claim(classId)) {
      boolean useCredit = entitlement.creditBalance() > 0;
      Instant hold = now.plus(properties.booking().paymentHoldMinutes(), ChronoUnit.MINUTES);
      BookingEntity booking =
          bookingService.placeClassBooking(memberId, snapshot, entitlement, useCredit, hold);
      boolean confirmed = booking.getStatus() == BookingStatus.CONFIRMED;
      JoinClassContract.postconditions(
          new JoinClassContract.JoinOutcome(
              confirmed, false, snapshot.seatsTaken() + 1, snapshot.capacity(), 1));
      return new JoinResult(
          bookingService.viewOf(booking),
          false,
          null,
          confirmed
              ? "You're booked into " + snapshot.title()
              : "Seat held for 10 minutes while you pay for " + snapshot.title(),
          confirmed,
          snapshot);
    }

    WaitlistEntryEntity entry = addToWaitlist(memberId, snapshot);
    JoinClassContract.postconditions(
        new JoinClassContract.JoinOutcome(
            false, true, snapshot.seatsTaken(), snapshot.capacity(), 1));
    return JoinResult.waitlisted(
        "Class is full. You're number " + entry.getPosition() + " on the waitlist.",
        entry.getPosition(),
        snapshot);
  }

  /** Adds a member to the end of a class waitlist with a strict, gap-free position. */
  @Transactional
  public WaitlistEntryEntity addToWaitlist(MemberId memberId, ClassSnapshot snapshot) {
    // Lock the class row so concurrent joiners get consecutive positions 1..n.
    jdbc.queryForList(
        "select id from fitness_class where id = ? for update",
        java.util.UUID.class,
        snapshot.id().value());
    WaitlistEntryEntity existing =
        waitlist.findByClassIdAndMemberId(snapshot.id().value(), memberId.value()).orElse(null);
    if (existing != null && WaitlistEntryEntity.WAITING.equals(existing.getStatus())) {
      return existing;
    }
    if (existing != null) {
      throw new com.slotsnap.shared.domain.PreconditionViolationException(
          "ALREADY_WAITLISTED", "You already had a waitlist entry for this class");
    }
    int position = waitlist.maxWaitingPosition(snapshot.id().value()) + 1;
    WaitlistEntryEntity entry = new WaitlistEntryEntity();
    entry.setClassId(snapshot.id().value());
    entry.setMemberId(memberId.value());
    entry.setPosition(position);
    entry.setOriginalPosition(waitlist.maxOriginalPosition(snapshot.id().value()) + 1);
    entry.setStatus(WaitlistEntryEntity.WAITING);
    waitlist.save(entry);
    outbox.append(
        WaitlistJoined.now(snapshot.id(), memberId, position, snapshot.title()),
        "class",
        snapshot.id().value());
    return entry;
  }

  /** Leaves the waitlist and compacts the positions of everyone behind. */
  @Transactional
  public void leave(MemberId memberId, ClassId classId) {
    WaitlistEntryEntity entry =
        waitlist
            .findByClassIdAndMemberId(classId.value(), memberId.value())
            .orElseThrow(
                () ->
                    new NotFoundException(
                        "WAITLIST_ENTRY_NOT_FOUND", "You are not on this class waitlist"));
    if (!WaitlistEntryEntity.WAITING.equals(entry.getStatus())) {
      throw new com.slotsnap.shared.domain.PreconditionViolationException(
          "WAITLIST_NOT_ACTIVE", "Your waitlist entry is " + entry.getStatus());
    }
    int position = entry.getPosition() == null ? entry.getOriginalPosition() : entry.getPosition();
    entry.setStatus(WaitlistEntryEntity.LEFT);
    entry.setPosition(null);
    entry.setResolvedAt(Instant.now());
    waitlist.save(entry);
    jdbc.update(
        "update waitlist_entry set position = position - 1 "
            + "where class_id = ? and status = 'WAITING' and position > ?",
        classId.value(),
        position);
    outbox.append(WaitlistLeft.now(classId, memberId, position), "class", classId.value());
  }

  /** Live waitlist status for one member and class. */
  public WaitlistStatus status(MemberId memberId, ClassId classId) {
    ClassSnapshot snapshot = facility.fitnessClass(classId);
    WaitlistEntryEntity entry =
        waitlist.findByClassIdAndMemberId(classId.value(), memberId.value()).orElse(null);
    BookingEntity booking =
        bookings
            .findByMemberIdAndClassIdAndStatusIn(memberId.value(), classId.value(), ACTIVE)
            .orElse(null);
    List<WaitlistEntryEntity> waiting =
        waitlist.findByClassIdAndStatusOrderByPositionAsc(
            classId.value(), WaitlistEntryEntity.WAITING);
    int position = entry == null || entry.getPosition() == null ? 0 : entry.getPosition();
    String state;
    if (booking != null) {
      state = booking.getStatus().name();
    } else if (entry == null) {
      state = "NOT_ON_LIST";
    } else {
      state = entry.getStatus();
    }
    return new WaitlistStatus(
        classId,
        snapshot.title(),
        state,
        position,
        waiting.size(),
        snapshot.seatsAvailable(),
        booking == null ? null : booking.getHoldExpiresAt(),
        booking == null ? null : BookingId.of(booking.getId()),
        snapshot.startsAt());
  }

  /** Waitlists the current member is on. */
  public List<WaitlistStatus> myWaitlists(MemberId memberId) {
    return waitlist.findByMemberIdOrderByCreatedAtDesc(memberId.value()).stream()
        .filter(e -> WaitlistEntryEntity.WAITING.equals(e.getStatus()))
        .map(e -> status(memberId, ClassId.of(e.getClassId())))
        .filter(Objects::nonNull)
        .toList();
  }

  /** Result of a join attempt. */
  public record JoinResult(
      com.slotsnap.booking.api.BookingView booking,
      boolean waitlisted,
      Integer position,
      String message,
      boolean confirmed,
      ClassSnapshot classInfo) {

    static JoinResult waitlisted(String message, Integer position, ClassSnapshot snapshot) {
      return new JoinResult(null, true, position, message, false, snapshot);
    }
  }

  /** Snapshot for the waitlist UI. */
  public record WaitlistStatus(
      ClassId classId,
      String classTitle,
      String state,
      int position,
      int totalWaiting,
      int seatsAvailable,
      Instant holdExpiresAt,
      BookingId bookingId,
      Instant startsAt) {}
}
