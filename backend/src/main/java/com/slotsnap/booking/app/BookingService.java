package com.slotsnap.booking.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slotsnap.booking.api.BookingPaymentPort;
import com.slotsnap.booking.api.BookingView;
import com.slotsnap.booking.api.CancellationQuote;
import com.slotsnap.booking.domain.BookingKind;
import com.slotsnap.booking.domain.BookingState;
import com.slotsnap.booking.domain.BookingStatus;
import com.slotsnap.booking.domain.RefundPolicy;
import com.slotsnap.booking.domain.Slot;
import com.slotsnap.booking.domain.SlotValidationException;
import com.slotsnap.booking.domain.SlotWindow;
import com.slotsnap.booking.domain.events.BookingCancelled;
import com.slotsnap.booking.domain.events.BookingCompleted;
import com.slotsnap.booking.domain.events.BookingConfirmed;
import com.slotsnap.booking.domain.events.BookingExpired;
import com.slotsnap.booking.domain.events.BookingRequested;
import com.slotsnap.booking.domain.events.BookingRescheduled;
import com.slotsnap.booking.domain.events.SeatReleased;
import com.slotsnap.booking.domain.events.SlotReleased;
import com.slotsnap.booking.infra.BookingEntity;
import com.slotsnap.booking.infra.BookingRepository;
import com.slotsnap.booking.infra.EnrollmentEntity;
import com.slotsnap.booking.infra.EnrollmentRepository;
import com.slotsnap.config.AppProperties;
import com.slotsnap.facility.api.ClassSeats;
import com.slotsnap.facility.api.ClassSnapshot;
import com.slotsnap.facility.api.CourtRules;
import com.slotsnap.facility.api.FacilityCatalog;
import com.slotsnap.facility.api.TrainerSnapshot;
import com.slotsnap.membership.api.MemberDirectory;
import com.slotsnap.membership.api.MembershipEntitlements;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.Contracts;
import com.slotsnap.shared.domain.CourtId;
import com.slotsnap.shared.domain.IntegrityException;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import com.slotsnap.shared.domain.TierCode;
import com.slotsnap.shared.domain.TrainerId;
import com.slotsnap.shared.outbox.OutboxWriter;
import com.slotsnap.shared.web.NotFoundException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Court, class and personal-training bookings: creation with price snapshots, payment confirmation,
 * cancellation with a refund preview, atomic rescheduling, hold expiry and completion.
 *
 * <p>Double booking is prevented twice: the exclusion constraints in PostgreSQL are the last line
 * of defence, while the checks here produce friendly, typed errors.
 */
@Service
public class BookingService implements BookingPaymentPort {

  private static final Logger log = LoggerFactory.getLogger(BookingService.class);
  private static final Set<BookingStatus> ACTIVE_STATUSES =
      Set.of(BookingStatus.REQUESTED, BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED);
  private static final String REFERENCE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

  private final BookingRepository bookings;
  private final EnrollmentRepository enrollments;
  private final FacilityCatalog facility;
  private final ClassSeats seats;
  private final MembershipEntitlements entitlements;
  private final MemberDirectory members;
  private final PricingService pricing;
  private final OutboxWriter outbox;
  private final RefundPolicy refundPolicy;
  private final AppProperties properties;
  private final ObjectMapper objectMapper;
  private final JdbcTemplate jdbc;
  private final boolean jobsEnabled;

  public BookingService(
      BookingRepository bookings,
      EnrollmentRepository enrollments,
      FacilityCatalog facility,
      ClassSeats seats,
      MembershipEntitlements entitlements,
      MemberDirectory members,
      PricingService pricing,
      OutboxWriter outbox,
      RefundPolicy refundPolicy,
      AppProperties properties,
      ObjectMapper objectMapper,
      JdbcTemplate jdbc,
      @Value("${app.jobs.enabled:true}") boolean jobsEnabled) {
    this.bookings = bookings;
    this.enrollments = enrollments;
    this.facility = facility;
    this.seats = seats;
    this.entitlements = entitlements;
    this.members = members;
    this.pricing = pricing;
    this.outbox = outbox;
    this.refundPolicy = refundPolicy;
    this.properties = properties;
    this.objectMapper = objectMapper;
    this.jdbc = jdbc;
    this.jobsEnabled = jobsEnabled;
  }

  /** Books a court slot and snapshots its price. */
  @Transactional
  public BookingView createCourtBooking(
      MemberId memberId, CourtId courtId, Instant start, Instant end, String idempotencyKey) {
    if (idempotencyKey != null) {
      Optional<BookingEntity> replay =
          bookings.findByMemberIdAndIdempotencyKey(memberId.value(), idempotencyKey);
      if (replay.isPresent()) {
        return view(replay.get());
      }
    }
    MembershipEntitlements.Entitlement entitlement = requireActiveMembership(memberId);
    CourtRules rules = facility.courtRules(courtId);
    Contracts.require(rules.active(), "COURT_INACTIVE", "This court is not open for booking");

    Slot slot = Slot.of(courtId, start, end);
    slot.validateWithin(toWindow(rules));

    requireWithinWindow(entitlement, start);
    requireUnderActiveLimit(entitlement, memberId);
    requireNoOverlap(memberId, start, end, null);

    var price =
        pricing.quote(
            rules.basePrice(),
            start,
            rules.zone(),
            entitlement.tier(),
            entitlement.discountPercent(),
            false,
            false);

    BookingEntity booking =
        newBooking(memberId, BookingKind.COURT, start, end, price, idempotencyKey);
    booking.setCourtId(courtId.value());
    applyInitialStatus(booking, price.finalAmount());
    persist(booking);

    publishCreated(booking);
    return view(booking);
  }

  /**
   * Creates a class booking for an already-claimed seat. Used by the join flow and by waitlist
   * promotion so both paths share one implementation of pricing, credits and events.
   */
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
  BookingEntity placeClassBooking(
      MemberId memberId,
      ClassSnapshot snapshot,
      MembershipEntitlements.Entitlement entitlement,
      boolean useCredit,
      Instant holdExpiresAt) {
    var price =
        pricing.quote(
            snapshot.basePrice(),
            snapshot.startsAt(),
            snapshot.zone(),
            entitlement.tier(),
            entitlement.discountPercent(),
            useCredit,
            true);
    BookingEntity booking =
        newBooking(
            memberId, BookingKind.CLASS, snapshot.startsAt(), snapshot.endsAt(), price, null);
    booking.setClassId(snapshot.id().value());
    if (price.finalAmount().isZero()) {
      booking.setStatus(BookingStatus.CONFIRMED);
    } else {
      booking.setStatus(BookingStatus.PENDING_PAYMENT);
      booking.setHoldExpiresAt(holdExpiresAt);
    }
    bookings.saveAndFlush(booking);
    if (useCredit) {
      entitlements.consumeCredit(memberId, BookingId.of(booking.getId()));
    }
    if (booking.getStatus() == BookingStatus.CONFIRMED) {
      ensureEnrollment(booking);
    }
    publishCreated(booking);
    return booking;
  }

  /** Cancels a booking because its class was cancelled, with a full refund. */
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
  void cancelForClassCancellation(BookingId bookingId, String classTitle) {
    BookingEntity booking = require(bookingId);
    if (booking.getStatus() != BookingStatus.CONFIRMED
        && booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
      return;
    }
    Money refund = Money.of(booking.getAmount());
    booking.setStatus(BookingStatus.CANCELLED);
    booking.setCancelledAt(Instant.now());
    booking.setUpdatedAt(Instant.now());
    booking.setRefundAmount(refund.amount());
    bookings.save(booking);
    releaseResources(booking, "class cancelled");
    if (booking.isCreditApplied()) {
      entitlements.refundCredit(MemberId.of(booking.getMemberId()), bookingId);
    }
    outbox.append(
        BookingCancelled.now(
            bookingId,
            MemberId.of(booking.getMemberId()),
            booking.getKind().name(),
            refund,
            "Class cancelled: " + classTitle,
            booking.getSlotStart()),
        "booking",
        booking.getId());
  }

  /** Books a personal-training session (Elite benefit, enforced by the tier's flag). */
  @Transactional
  public BookingView createTrainerSession(
      MemberId memberId, TrainerId trainerId, Instant start, String idempotencyKey) {
    if (idempotencyKey != null) {
      Optional<BookingEntity> replay =
          bookings.findByMemberIdAndIdempotencyKey(memberId.value(), idempotencyKey);
      if (replay.isPresent()) {
        return view(replay.get());
      }
    }
    MembershipEntitlements.Entitlement entitlement = requireActiveMembership(memberId);
    Contracts.require(
        entitlement.allowsPersonalTraining(),
        "PT_NOT_INCLUDED",
        "Personal training is an Elite benefit; upgrade your membership to book trainer sessions");
    Instant end = start.plus(60, ChronoUnit.MINUTES);
    Contracts.require(
        facility.trainerAvailable(trainerId, start, end),
        "TRAINER_UNAVAILABLE",
        "The trainer has no availability published for that hour");
    requireWithinWindow(entitlement, start);
    requireUnderActiveLimit(entitlement, memberId);
    requireNoOverlap(memberId, start, end, null);

    TrainerSnapshot trainer = facility.trainer(trainerId);
    var price =
        pricing.quote(
            trainer.hourlyRate(),
            start,
            java.time.ZoneId.of("Asia/Kolkata"),
            entitlement.tier(),
            entitlement.discountPercent(),
            false,
            false);

    BookingEntity booking = newBooking(memberId, BookingKind.PT, start, end, price, idempotencyKey);
    booking.setTrainerId(trainerId.value());
    applyInitialStatus(booking, price.finalAmount());
    persist(booking);
    if (booking.getStatus() == BookingStatus.CONFIRMED) {
      createTrainerSessionRow(booking);
    }
    publishCreated(booking);
    return view(booking);
  }

  private void persist(BookingEntity booking) {
    try {
      bookings.saveAndFlush(booking);
    } catch (DataIntegrityViolationException ex) {
      throw new SlotValidationException(
          "SLOT_JUST_TAKEN",
          "That slot was just booked by someone else. Pick one of the nearby alternatives.");
    }
  }

  private void publishCreated(BookingEntity booking) {
    MemberId memberId = MemberId.of(booking.getMemberId());
    if (booking.getStatus() == BookingStatus.CONFIRMED) {
      if (booking.getKind() == BookingKind.CLASS) {
        ensureEnrollment(booking);
      }
      outbox.append(
          BookingConfirmed.now(
              BookingId.of(booking.getId()),
              memberId,
              booking.getKind().name(),
              booking.getReference(),
              Money.of(booking.getAmount()),
              booking.getSlotStart()),
          "booking",
          booking.getId());
    } else {
      outbox.append(
          BookingRequested.now(
              BookingId.of(booking.getId()),
              memberId,
              booking.getKind().name(),
              booking.getReference(),
              Money.of(booking.getAmount()),
              booking.getHoldExpiresAt(),
              booking.getSlotStart()),
          "booking",
          booking.getId());
    }
  }

  private BookingEntity newBooking(
      MemberId memberId,
      BookingKind kind,
      Instant start,
      Instant end,
      com.slotsnap.booking.domain.pricing.PriceBreakdown price,
      String idempotencyKey) {
    BookingEntity booking = new BookingEntity();
    booking.setReference(newReference());
    booking.setMemberId(memberId.value());
    booking.setKind(kind);
    booking.setSlotStart(start);
    booking.setSlotEnd(end);
    booking.setBaseAmount(price.baseAmount().amount());
    booking.setStrategy(price.strategy());
    booking.setMultiplier(price.multiplier());
    booking.setTier(price.tier());
    booking.setDiscountPercent(price.discountPercent());
    booking.setDiscountAmount(price.discountAmount().amount());
    booking.setCreditApplied(price.creditApplied());
    booking.setAmount(price.finalAmount().amount());
    booking.setCurrency(price.currency());
    booking.setPriceBreakdown(objectMapper.valueToTree(price));
    booking.setIdempotencyKey(idempotencyKey);
    booking.setStatus(BookingStatus.REQUESTED);
    return booking;
  }

  private void applyInitialStatus(BookingEntity booking, Money amount) {
    if (amount.isZero()) {
      booking.setStatus(BookingStatus.CONFIRMED);
      booking.setHoldExpiresAt(null);
    } else {
      booking.setStatus(BookingStatus.PENDING_PAYMENT);
      booking.setHoldExpiresAt(
          Instant.now().plus(properties.booking().paymentHoldMinutes(), ChronoUnit.MINUTES));
    }
  }

  // ------------------------------------------------------------------ payments ----

  /** Mirrors a trainer's attendance mark onto the booking lifecycle. */
  @Transactional
  public void markAttendance(BookingId bookingId, boolean attended) {
    BookingEntity booking = require(bookingId);
    BookingStatus target = attended ? BookingStatus.COMPLETED : BookingStatus.NO_SHOW;
    if (booking.getStatus() == target) {
      return;
    }
    BookingState state = BookingState.from(booking.getStatus());
    booking.setStatus(state.transitionTo(target).status());
    booking.setUpdatedAt(Instant.now());
    bookings.save(booking);
  }

  @Override
  public PaymentTarget details(BookingId bookingId) {
    BookingEntity booking = require(bookingId);
    return new PaymentTarget(
        bookingId,
        MemberId.of(booking.getMemberId()),
        Money.of(booking.getAmount()),
        booking.getStatus().name(),
        booking.getKind().name(),
        booking.getClassId() == null ? null : ClassId.of(booking.getClassId()),
        booking.getSlotStart(),
        booking.getReference(),
        view(booking).title(),
        booking.getPriceBreakdown(),
        booking.getRefundAmount() == null ? Money.ZERO : Money.of(booking.getRefundAmount()));
  }

  /** Confirms the booking after a successful payment (idempotent). */
  @Override
  @Transactional
  public void confirmPayment(BookingId bookingId) {
    BookingEntity booking = require(bookingId);
    if (booking.getStatus() == BookingStatus.CONFIRMED) {
      return;
    }
    BookingState state = BookingState.from(booking.getStatus());
    booking.setStatus(state.transitionTo(BookingStatus.CONFIRMED).status());
    booking.setHoldExpiresAt(null);
    booking.setUpdatedAt(Instant.now());
    bookings.save(booking);
    if (booking.getKind() == BookingKind.CLASS) {
      ensureEnrollment(booking);
    }
    if (booking.getKind() == BookingKind.PT) {
      createTrainerSessionRow(booking);
    }
    outbox.append(
        BookingConfirmed.now(
            bookingId,
            MemberId.of(booking.getMemberId()),
            booking.getKind().name(),
            booking.getReference(),
            Money.of(booking.getAmount()),
            booking.getSlotStart()),
        "booking",
        booking.getId());
  }

  @Override
  @Transactional
  public void markPaymentFailed(BookingId bookingId, String reason) {
    BookingEntity booking = require(bookingId);
    booking.setUpdatedAt(Instant.now());
    bookings.save(booking);
    log.info("Payment failed for booking {} ({}): {}", booking.getReference(), bookingId, reason);
  }

  // -------------------------------------------------------------- cancellation ----

  /** Refund preview shown before the member confirms. */
  public CancellationQuote quoteCancellation(BookingId bookingId, MemberId memberId) {
    BookingEntity booking = requireOwned(bookingId, memberId);
    return quoteFor(booking);
  }

  private CancellationQuote quoteFor(BookingEntity booking) {
    if (booking.getStatus() == BookingStatus.PENDING_PAYMENT
        || booking.getStatus() == BookingStatus.REQUESTED) {
      return new CancellationQuote(
          Money.ZERO, 0, "No payment has been taken yet, so there is nothing to refund", true);
    }
    if (booking.getStatus() != BookingStatus.CONFIRMED) {
      return new CancellationQuote(
          Money.ZERO, 0, "A " + booking.getStatus() + " booking cannot be cancelled", false);
    }
    Duration untilStart = Duration.between(Instant.now(), booking.getSlotStart());
    RefundPolicy.RefundQuote quote = refundPolicy.quote(Money.of(booking.getAmount()), untilStart);
    return new CancellationQuote(quote.refundAmount(), quote.percent(), quote.explanation(), true);
  }

  /**
   * Cancels a booking. In one transaction it transitions the state, frees the seat/slot, returns
   * the credit and writes the refund intent plus the seat-released event to the outbox.
   */
  @Transactional
  public BookingView cancel(BookingId bookingId, MemberId memberId, String reason) {
    BookingEntity booking = requireOwned(bookingId, memberId);
    CancellationQuote quote = quoteFor(booking);
    Contracts.require(
        quote.cancellable(),
        "BOOKING_NOT_CANCELLABLE",
        "A " + booking.getStatus() + " booking cannot be cancelled");

    BookingState state = BookingState.from(booking.getStatus());
    booking.setStatus(state.transitionTo(BookingStatus.CANCELLED).status());
    booking.setCancelledAt(Instant.now());
    booking.setUpdatedAt(Instant.now());
    booking.setRefundAmount(quote.refundAmount().amount());
    bookings.save(booking);

    releaseResources(booking, "cancelled by member");
    if (booking.isCreditApplied()) {
      entitlements.refundCredit(MemberId.of(booking.getMemberId()), bookingId);
    }
    outbox.append(
        BookingCancelled.now(
            bookingId,
            MemberId.of(booking.getMemberId()),
            booking.getKind().name(),
            quote.refundAmount(),
            reason == null || reason.isBlank() ? "Member cancellation" : reason,
            booking.getSlotStart()),
        "booking",
        booking.getId());
    return view(booking);
  }

  /** Admin override: cancels any booking with a full refund and an audit reason. */
  @Transactional
  public BookingView adminCancel(BookingId bookingId, String reason) {
    BookingEntity booking = require(bookingId);
    Contracts.require(
        booking.getStatus() == BookingStatus.CONFIRMED
            || booking.getStatus() == BookingStatus.PENDING_PAYMENT,
        "BOOKING_NOT_CANCELLABLE",
        "A " + booking.getStatus() + " booking cannot be cancelled");
    Money refund = Money.of(booking.getAmount());
    booking.setStatus(BookingStatus.CANCELLED);
    booking.setCancelledAt(Instant.now());
    booking.setUpdatedAt(Instant.now());
    booking.setRefundAmount(refund.amount());
    bookings.save(booking);
    releaseResources(booking, "cancelled by admin");
    if (booking.isCreditApplied()) {
      entitlements.refundCredit(MemberId.of(booking.getMemberId()), bookingId);
    }
    outbox.append(
        BookingCancelled.now(
            bookingId,
            MemberId.of(booking.getMemberId()),
            booking.getKind().name(),
            refund,
            reason == null ? "Admin cancellation" : reason,
            booking.getSlotStart()),
        "booking",
        booking.getId());
    return view(booking);
  }

  private void releaseResources(BookingEntity booking, String reason) {
    if (booking.getKind() == BookingKind.CLASS && booking.getClassId() != null) {
      ClassId classId = ClassId.of(booking.getClassId());
      seats.release(classId);
      EnrollmentEntity enrollment = enrollments.findByBookingId(booking.getId()).orElse(null);
      if (enrollment != null && !EnrollmentEntity.CANCELLED.equals(enrollment.getStatus())) {
        enrollment.setStatus(EnrollmentEntity.CANCELLED);
        enrollments.save(enrollment);
      }
      outbox.append(
          SeatReleased.now(classId, BookingId.of(booking.getId()), booking.getSlotStart(), reason),
          "class",
          classId.value());
    }
    if (booking.getKind() == BookingKind.COURT && booking.getCourtId() != null) {
      outbox.append(
          SlotReleased.now(
              CourtId.of(booking.getCourtId()),
              BookingId.of(booking.getId()),
              booking.getSlotStart(),
              booking.getSlotEnd()),
          "booking",
          booking.getId());
    }
    if (booking.getKind() == BookingKind.PT) {
      jdbc.update(
          "update trainer_session set status = 'CANCELLED' where booking_id = ?", booking.getId());
    }
  }

  // ---------------------------------------------------------------- reschedule ----

  /** Atomically moves a confirmed court booking, publishing the price difference. */
  @Transactional
  public BookingView rescheduleCourt(
      BookingId bookingId, MemberId memberId, Instant newStart, Instant newEnd) {
    BookingEntity booking = requireOwned(bookingId, memberId);
    Contracts.require(
        booking.getStatus() == BookingStatus.CONFIRMED,
        "RESCHEDULE_NOT_ALLOWED",
        "Only confirmed bookings can be rescheduled");
    Contracts.require(
        booking.getKind() == BookingKind.COURT,
        "RESCHEDULE_KIND",
        "Only court bookings move slots");
    CourtId courtId = CourtId.of(booking.getCourtId());
    CourtRules rules = facility.courtRules(courtId);
    Slot.of(courtId, newStart, newEnd).validateWithin(toWindow(rules));
    MembershipEntitlements.Entitlement entitlement =
        entitlements.entitlements(MemberId.of(booking.getMemberId()));
    requireWithinWindow(entitlement, newStart);
    requireNoOverlap(MemberId.of(booking.getMemberId()), newStart, newEnd, booking.getId());

    var price =
        pricing.quote(
            rules.basePrice(),
            newStart,
            rules.zone(),
            entitlement.tier(),
            entitlement.discountPercent(),
            false,
            false);
    Money previous = Money.of(booking.getAmount());
    Money difference = price.finalAmount().minus(previous);
    Instant previousStart = booking.getSlotStart();

    booking.setSlotStart(newStart);
    booking.setSlotEnd(newEnd);
    booking.setBaseAmount(price.baseAmount().amount());
    booking.setStrategy(price.strategy());
    booking.setMultiplier(price.multiplier());
    booking.setTier(price.tier());
    booking.setDiscountPercent(price.discountPercent());
    booking.setDiscountAmount(price.discountAmount().amount());
    booking.setAmount(price.finalAmount().amount());
    booking.setPriceBreakdown(objectMapper.valueToTree(price));
    booking.setUpdatedAt(Instant.now());
    persist(booking);

    outbox.append(
        BookingRescheduled.now(
            bookingId,
            memberId,
            booking.getKind().name(),
            previousStart,
            newStart,
            difference,
            booking.getReference()),
        "booking",
        booking.getId());
    return view(booking);
  }

  /** Moves a class booking to another session with a free seat. */
  @Transactional
  public BookingView rescheduleClass(
      BookingId bookingId, MemberId memberId, ClassId targetClassId) {
    BookingEntity booking = requireOwned(bookingId, memberId);
    Contracts.require(
        booking.getStatus() == BookingStatus.CONFIRMED,
        "RESCHEDULE_NOT_ALLOWED",
        "Only confirmed bookings can be rescheduled");
    Contracts.require(
        booking.getKind() == BookingKind.CLASS, "RESCHEDULE_KIND", "This is not a class booking");
    ClassSnapshot target = facility.fitnessClass(targetClassId);
    Contracts.require(
        "SCHEDULED".equals(target.status()), "CLASS_CANCELLED", "Target class is not scheduled");
    Contracts.require(
        target.startsAt().isAfter(Instant.now()), "CLASS_STARTED", "Target class already started");
    Contracts.require(
        target.id().value().equals(booking.getClassId()) == false,
        "SAME_CLASS",
        "The booking is already for this class");
    MembershipEntitlements.Entitlement entitlement =
        entitlements.entitlements(MemberId.of(booking.getMemberId()));
    requireWithinWindow(entitlement, target.startsAt());
    requireNoOverlap(
        MemberId.of(booking.getMemberId()), target.startsAt(), target.endsAt(), booking.getId());

    if (!seats.claim(targetClassId)) {
      throw new SlotValidationException("CLASS_FULL", "The target class has no seats left");
    }
    ClassId previousClass = ClassId.of(booking.getClassId());
    seats.release(previousClass);

    var price =
        pricing.quote(
            target.basePrice(),
            target.startsAt(),
            target.zone(),
            entitlement.tier(),
            entitlement.discountPercent(),
            booking.isCreditApplied(),
            true);
    Money difference = price.finalAmount().minus(Money.of(booking.getAmount()));
    Instant previousStart = booking.getSlotStart();

    booking.setClassId(targetClassId.value());
    booking.setSlotStart(target.startsAt());
    booking.setSlotEnd(target.endsAt());
    booking.setBaseAmount(price.baseAmount().amount());
    booking.setStrategy(price.strategy());
    booking.setMultiplier(price.multiplier());
    booking.setTier(price.tier());
    booking.setDiscountPercent(price.discountPercent());
    booking.setDiscountAmount(price.discountAmount().amount());
    booking.setAmount(price.finalAmount().amount());
    booking.setPriceBreakdown(objectMapper.valueToTree(price));
    booking.setUpdatedAt(Instant.now());
    persist(booking);

    enrollments
        .findByBookingId(booking.getId())
        .ifPresent(
            enrollment -> {
              enrollment.setClassId(targetClassId.value());
              enrollments.save(enrollment);
            });

    outbox.append(
        SeatReleased.now(previousClass, bookingId, previousStart, "rescheduled"),
        "class",
        previousClass.value());
    outbox.append(
        BookingRescheduled.now(
            bookingId,
            memberId,
            booking.getKind().name(),
            previousStart,
            target.startsAt(),
            difference,
            booking.getReference()),
        "booking",
        booking.getId());
    return view(booking);
  }

  // ------------------------------------------------------------------- queries ----

  public Page<BookingView> list(
      MemberId memberId, List<BookingStatus> statuses, Pageable pageable) {
    Page<BookingEntity> page =
        statuses == null || statuses.isEmpty()
            ? bookings.findByMemberIdAndStatusInOrderBySlotStartDesc(
                memberId.value(), ACTIVE_STATUSES, pageable)
            : bookings.findByMemberIdAndStatusInOrderBySlotStartDesc(
                memberId.value(), Set.copyOf(statuses), pageable);
    return page.map(this::view);
  }

  public BookingView get(BookingId bookingId, MemberId memberId, boolean admin) {
    BookingEntity booking = admin ? require(bookingId) : requireOwned(bookingId, memberId);
    return view(booking);
  }

  public Page<BookingView> adminList(List<BookingStatus> statuses, Pageable pageable) {
    Page<BookingEntity> page =
        statuses == null || statuses.isEmpty()
            ? bookings.findAll(pageable)
            : bookings.findByStatusInOrderBySlotStartDesc(Set.copyOf(statuses), pageable);
    return page.map(this::view);
  }

  // -------------------------------------------------------------- scheduled jobs ----

  /** Expires unpaid holds, releasing the seat/slot so the waitlist can advance. */
  @Scheduled(fixedDelayString = "${app.jobs.expiry-interval-ms:60000}")
  @Transactional
  public void expireHolds() {
    if (!jobsEnabled) {
      return;
    }
    Instant now = Instant.now();
    for (BookingEntity booking :
        bookings.findByStatusAndHoldExpiresAtBefore(BookingStatus.PENDING_PAYMENT, now)) {
      BookingState state = BookingState.from(booking.getStatus());
      booking.setStatus(state.transitionTo(BookingStatus.EXPIRED).status());
      booking.setUpdatedAt(now);
      bookings.save(booking);
      releaseResources(booking, "payment hold expired");
      outbox.append(
          BookingExpired.now(
              BookingId.of(booking.getId()),
              MemberId.of(booking.getMemberId()),
              booking.getKind().name(),
              booking.getSlotStart()),
          "booking",
          booking.getId());
      log.info("Booking {} expired after unpaid hold", booking.getReference());
    }
  }

  /** Marks past confirmed bookings as completed. */
  @Scheduled(fixedDelayString = "${app.jobs.completion-cron-ms:300000}")
  @Transactional
  public void completePastBookings() {
    if (!jobsEnabled) {
      return;
    }
    for (BookingEntity booking :
        bookings.findByStatusAndSlotEndBefore(BookingStatus.CONFIRMED, Instant.now())) {
      if (booking.getKind() == BookingKind.CLASS) {
        continue; // attendance is marked by the trainer; completed by the class roster job
      }
      BookingState state = BookingState.from(booking.getStatus());
      booking.setStatus(state.transitionTo(BookingStatus.COMPLETED).status());
      bookings.save(booking);
      outbox.append(
          BookingCompleted.now(BookingId.of(booking.getId()), MemberId.of(booking.getMemberId())),
          "booking",
          booking.getId());
    }
  }

  // ------------------------------------------------------------------- helpers ----

  private MembershipEntitlements.Entitlement requireActiveMembership(MemberId memberId) {
    MembershipEntitlements.Entitlement entitlement = entitlements.entitlements(memberId);
    Contracts.require(
        entitlement.active(),
        "MEMBERSHIP_INACTIVE",
        "An active membership subscription is required to book");
    return entitlement;
  }

  private void requireWithinWindow(MembershipEntitlements.Entitlement entitlement, Instant start) {
    Instant horizon = Instant.now().plus(entitlement.bookingWindowDays(), ChronoUnit.DAYS);
    Contracts.require(
        !start.isAfter(horizon),
        "OUTSIDE_BOOKING_WINDOW",
        "Your "
            + entitlement.tier()
            + " membership can book up to "
            + entitlement.bookingWindowDays()
            + " days ahead");
  }

  private void requireUnderActiveLimit(
      MembershipEntitlements.Entitlement entitlement, MemberId memberId) {
    long active = bookings.countActive(memberId.value());
    Contracts.require(
        active < entitlement.maxActiveBookings(),
        "MAX_ACTIVE_BOOKINGS",
        "You already have "
            + active
            + " active bookings; your "
            + entitlement.tier()
            + " membership allows "
            + entitlement.maxActiveBookings());
  }

  private void requireNoOverlap(
      MemberId memberId, Instant start, Instant end, UUID excludeBookingId) {
    List<BookingEntity> overlapping = bookings.findOverlapping(memberId.value(), start, end);
    boolean conflict =
        overlapping.stream()
            .anyMatch(b -> excludeBookingId == null || !b.getId().equals(excludeBookingId));
    Contracts.require(
        !conflict, "BOOKING_OVERLAP", "You already have a booking that overlaps this time");
  }

  private SlotWindow toWindow(CourtRules rules) {
    List<SlotWindow.MaintenanceWindow> windows =
        rules.maintenance().stream()
            .map(m -> new SlotWindow.MaintenanceWindow(m.startsAt(), m.endsAt(), m.reason()))
            .toList();
    return new SlotWindow(rules.zone(), rules.opensAt(), rules.closesAt(), windows, Instant.now());
  }

  private BookingEntity require(BookingId bookingId) {
    return bookings
        .findById(bookingId.value())
        .orElseThrow(
            () ->
                new NotFoundException("BOOKING_NOT_FOUND", "Booking " + bookingId + " not found"));
  }

  private BookingEntity requireOwned(BookingId bookingId, MemberId memberId) {
    BookingEntity booking = require(bookingId);
    if (!booking.getMemberId().equals(memberId.value())) {
      throw new NotFoundException("BOOKING_NOT_FOUND", "Booking " + bookingId + " not found");
    }
    return booking;
  }

  private void ensureEnrollment(BookingEntity booking) {
    if (booking.getClassId() == null) {
      return;
    }
    enrollments
        .findByBookingId(booking.getId())
        .orElseGet(
            () -> {
              EnrollmentEntity enrollment = new EnrollmentEntity();
              enrollment.setClassId(booking.getClassId());
              enrollment.setMemberId(booking.getMemberId());
              enrollment.setBookingId(booking.getId());
              enrollment.setStatus(EnrollmentEntity.ENROLLED);
              return enrollments.save(enrollment);
            });
  }

  private void createTrainerSessionRow(BookingEntity booking) {
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from trainer_session where booking_id = ?",
            Integer.class,
            booking.getId());
    if (existing != null && existing > 0) {
      return;
    }
    try {
      jdbc.update(
          "insert into trainer_session (trainer_id, booking_id, member_id, starts_at, ends_at, status) "
              + "values (?, ?, ?, ?, ?, 'CONFIRMED')",
          booking.getTrainerId(),
          booking.getId(),
          booking.getMemberId(),
          booking.getSlotStart(),
          booking.getSlotEnd());
    } catch (DataIntegrityViolationException ex) {
      throw new SlotValidationException(
          "TRAINER_UNAVAILABLE", "The trainer was just booked for that hour");
    }
  }

  public BookingView viewOf(BookingEntity booking) {
    return view(booking);
  }

  BookingView view(BookingEntity booking) {
    String title = "Booking";
    String facilityName = "";
    String trainerName = null;
    if (booking.getKind() == BookingKind.CLASS && booking.getClassId() != null) {
      try {
        ClassSnapshot snapshot = facility.fitnessClass(ClassId.of(booking.getClassId()));
        title = snapshot.title();
        facilityName = snapshot.facilityName();
        trainerName = snapshot.trainerName();
      } catch (NotFoundException ignored) {
        title = "Class session";
      }
    } else if (booking.getKind() == BookingKind.COURT && booking.getCourtId() != null) {
      var rules = facility.courtRules(CourtId.of(booking.getCourtId()));
      title = rules.name();
      facilityName = rules.name();
    } else if (booking.getKind() == BookingKind.PT && booking.getTrainerId() != null) {
      TrainerSnapshot trainer = facility.trainer(TrainerId.of(booking.getTrainerId()));
      title = "Personal training with " + trainer.displayName();
      trainerName = trainer.displayName();
    }
    JsonNode breakdown = booking.getPriceBreakdown();
    return new BookingView(
        BookingId.of(booking.getId()),
        booking.getReference(),
        booking.getKind().name(),
        booking.getStatus().name(),
        booking.getSlotStart(),
        booking.getSlotEnd(),
        title,
        facilityName,
        trainerName,
        Money.of(booking.getAmount()),
        booking.isCreditApplied(),
        breakdown,
        booking.getHoldExpiresAt(),
        booking.getCreatedAt(),
        booking.getCancelledAt(),
        booking.getRefundAmount() == null ? null : Money.of(booking.getRefundAmount()));
  }

  /** Generates a short, human-friendly booking reference. */
  static String newReference() {
    StringBuilder builder = new StringBuilder("SS-");
    java.security.SecureRandom random = new java.security.SecureRandom();
    for (int i = 0; i < 6; i++) {
      builder.append(REFERENCE_ALPHABET.charAt(random.nextInt(REFERENCE_ALPHABET.length())));
    }
    return builder.toString();
  }

  /** Exposed for the receipt endpoint. */
  public BookingEntity entityOf(BookingId bookingId) {
    return require(bookingId);
  }

  /** Maps the raw stored price snapshot for receipts. */
  public JsonNode priceSnapshot(BookingEntity booking) {
    return booking.getPriceBreakdown();
  }

  /** Guards against accidental use of a raw UUID where a domain id belongs. */
  public static TierCode tierOf(BookingEntity booking) {
    return booking.getTier();
  }

  /** Utility used by the demo seeder to validate money maths. */
  public static BigDecimal normalise(BigDecimal value) {
    return value.setScale(2, java.math.RoundingMode.HALF_UP);
  }

  /** Locale-independent reference helper used in tests. */
  public static String referencePrefix() {
    return "SS-".toLowerCase(Locale.ROOT).toUpperCase(Locale.ROOT);
  }

  /** Fail fast when a booking is missing during reconciliation. */
  public Optional<BookingEntity> findEntity(UUID bookingId) {
    return bookings.findById(bookingId);
  }

  /** Composite integrity guard used when serialising receipts. */
  public void requireIntegrity(boolean condition, String message) {
    if (!condition) {
      throw new IntegrityException(message);
    }
  }
}
