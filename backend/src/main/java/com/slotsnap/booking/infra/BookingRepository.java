package com.slotsnap.booking.infra;

import com.slotsnap.booking.domain.BookingStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Persistence for bookings. */
public interface BookingRepository extends JpaRepository<BookingEntity, UUID> {

  Optional<BookingEntity> findByMemberIdAndIdempotencyKey(UUID memberId, String idempotencyKey);

  Optional<BookingEntity> findByMemberIdAndClassIdAndStatusIn(
      UUID memberId, UUID classId, Collection<BookingStatus> statuses);

  List<BookingEntity> findByMemberIdOrderBySlotStartDesc(UUID memberId);

  Page<BookingEntity> findByMemberIdAndStatusInOrderBySlotStartDesc(
      UUID memberId, Collection<BookingStatus> statuses, Pageable pageable);

  Page<BookingEntity> findByStatusInOrderBySlotStartDesc(
      Collection<BookingStatus> statuses, Pageable pageable);

  Page<BookingEntity> findByStatusOrderBySlotStartDesc(BookingStatus status, Pageable pageable);

  List<BookingEntity> findByClassIdAndStatusIn(UUID classId, Collection<BookingStatus> statuses);

  List<BookingEntity> findByStatusAndHoldExpiresAtBefore(BookingStatus status, Instant cutoff);

  List<BookingEntity> findByStatusAndSlotEndBefore(BookingStatus status, Instant cutoff);

  @Query(
      "select count(b) from BookingEntity b where b.memberId = :memberId "
          + "and b.status in ('REQUESTED','PENDING_PAYMENT','CONFIRMED')")
  long countActive(UUID memberId);

  @Query(
      "select b from BookingEntity b where b.memberId = :memberId "
          + "and b.status in ('REQUESTED','PENDING_PAYMENT','CONFIRMED','COMPLETED') "
          + "and b.slotStart < :end and b.slotEnd > :start")
  List<BookingEntity> findOverlapping(UUID memberId, Instant start, Instant end);

  @Query(
      "select b from BookingEntity b where b.courtId = :courtId "
          + "and b.status in ('REQUESTED','PENDING_PAYMENT','CONFIRMED','COMPLETED') "
          + "and b.slotStart < :end and b.slotEnd > :start")
  List<BookingEntity> findCourtOverlapping(UUID courtId, Instant start, Instant end);

  @Query(
      "select b from BookingEntity b where b.status in ('REQUESTED','PENDING_PAYMENT','CONFIRMED','COMPLETED') "
          + "and b.slotStart < :end and b.slotEnd > :start order by b.slotStart")
  List<BookingEntity> findActiveBetween(Instant start, Instant end);

  @Query(
      "select b from BookingEntity b where b.classId = :classId "
          + "and b.status in ('REQUESTED','PENDING_PAYMENT','CONFIRMED','COMPLETED')")
  List<BookingEntity> findActiveForClass(UUID classId);

  long countByStatus(BookingStatus status);
}
