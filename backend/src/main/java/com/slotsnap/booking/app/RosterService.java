package com.slotsnap.booking.app;

import com.slotsnap.booking.infra.BookingEntity;
import com.slotsnap.booking.infra.BookingRepository;
import com.slotsnap.booking.infra.EnrollmentEntity;
import com.slotsnap.booking.infra.EnrollmentRepository;
import com.slotsnap.facility.api.ClassSnapshot;
import com.slotsnap.facility.api.FacilityCatalog;
import com.slotsnap.membership.api.MemberDirectory;
import com.slotsnap.membership.api.MemberSnapshot;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.ClassId;
import com.slotsnap.shared.domain.DomainException;
import com.slotsnap.shared.domain.TrainerId;
import com.slotsnap.shared.web.NotFoundException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Trainer-facing roster, attendance marking and class schedule. */
@Service
public class RosterService {

  private final EnrollmentRepository enrollments;
  private final BookingRepository bookings;
  private final MemberDirectory members;
  private final FacilityCatalog facility;
  private final BookingService bookingService;

  public RosterService(
      EnrollmentRepository enrollments,
      BookingRepository bookings,
      MemberDirectory members,
      FacilityCatalog facility,
      BookingService bookingService) {
    this.enrollments = enrollments;
    this.bookings = bookings;
    this.members = members;
    this.facility = facility;
    this.bookingService = bookingService;
  }

  /** Roster for a class the trainer owns (admins may see every class). */
  public List<RosterEntry> roster(ClassId classId, TrainerId trainerId, boolean admin) {
    ClassSnapshot snapshot = facility.fitnessClass(classId);
    authorize(snapshot, trainerId, admin);
    List<EnrollmentEntity> rows = enrollments.findByClassIdOrderByCreatedAt(classId.value());
    Map<UUID, MemberSnapshot> byId =
        members
            .findByIds(
                rows.stream()
                    .map(e -> com.slotsnap.shared.domain.MemberId.of(e.getMemberId()))
                    .toList())
            .stream()
            .collect(Collectors.toMap(m -> m.id().value(), Function.identity()));
    return rows.stream()
        .map(
            row -> {
              MemberSnapshot member = byId.get(row.getMemberId());
              BookingEntity booking = bookings.findById(row.getBookingId()).orElse(null);
              return new RosterEntry(
                  com.slotsnap.shared.domain.MemberId.of(row.getMemberId()),
                  member == null ? "Member" : member.fullName(),
                  member == null ? "" : member.email(),
                  row.getStatus(),
                  booking == null ? "" : booking.getReference(),
                  booking == null ? null : booking.getStatus().name(),
                  row.getMarkedAt());
            })
        .toList();
  }

  /** Marks attendance and mirrors the booking status. */
  @Transactional
  public void mark(
      ClassId classId,
      UUID memberId,
      String status,
      TrainerId trainerId,
      boolean admin,
      UUID actor) {
    ClassSnapshot snapshot = facility.fitnessClass(classId);
    authorize(snapshot, trainerId, admin);
    if (!EnrollmentEntity.ATTENDED.equals(status) && !EnrollmentEntity.NO_SHOW.equals(status)) {
      throw new IllegalArgumentException("Attendance must be ATTENDED or NO_SHOW");
    }
    EnrollmentEntity enrollment =
        enrollments
            .findByClassIdAndMemberId(classId.value(), memberId)
            .orElseThrow(
                () -> new NotFoundException("ENROLLMENT_NOT_FOUND", "Member is not enrolled"));
    if (!EnrollmentEntity.ENROLLED.equals(enrollment.getStatus())) {
      throw new com.slotsnap.shared.domain.PreconditionViolationException(
          "ATTENDANCE_ALREADY_MARKED",
          "Attendance for this member is already " + enrollment.getStatus());
    }
    enrollment.setStatus(status);
    enrollment.setMarkedAt(Instant.now());
    enrollment.setMarkedBy(actor);
    enrollments.save(enrollment);
    bookingService.markAttendance(
        BookingId.of(enrollment.getBookingId()), EnrollmentEntity.ATTENDED.equals(status));
  }

  /** Classes and personal sessions for a trainer in a window. */
  public List<TrainerClass> schedule(TrainerId trainerId, Instant from, Instant to) {
    return facility.classes(from, to, null, null, false).stream()
        .filter(c -> c.trainerId() != null && c.trainerId().equals(trainerId))
        .map(
            c ->
                new TrainerClass(
                    c.id(),
                    c.title(),
                    c.startsAt(),
                    c.endsAt(),
                    c.capacity(),
                    c.seatsTaken(),
                    (int)
                        enrollments.countByClassIdAndStatusIn(
                            c.id().value(), List.of(EnrollmentEntity.ENROLLED)),
                    c.facilityName(),
                    c.status(),
                    c.sport()))
        .toList();
  }

  private void authorize(ClassSnapshot snapshot, TrainerId trainerId, boolean admin) {
    if (admin) {
      return;
    }
    if (snapshot.trainerId() == null || !snapshot.trainerId().equals(trainerId)) {
      throw new DomainException(
          "FORBIDDEN_NOT_YOUR_CLASS", "This class belongs to another trainer") {};
    }
  }

  /** One roster row. */
  public record RosterEntry(
      com.slotsnap.shared.domain.MemberId memberId,
      String memberName,
      String email,
      String enrollmentStatus,
      String bookingReference,
      String bookingStatus,
      Instant markedAt) {}

  /** One class in the trainer schedule. */
  public record TrainerClass(
      ClassId id,
      String title,
      Instant startsAt,
      Instant endsAt,
      int capacity,
      int seatsTaken,
      int enrolled,
      String facility,
      String status,
      String sport) {}

  /** Default window for trainer schedules. */
  public static Instant defaultFrom() {
    return Instant.now().truncatedTo(ChronoUnit.DAYS);
  }

  /** Default schedule look-ahead. */
  public static Instant defaultTo() {
    return defaultFrom().plus(30, ChronoUnit.DAYS);
  }
}
