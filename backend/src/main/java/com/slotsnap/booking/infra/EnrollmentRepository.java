package com.slotsnap.booking.infra;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for class enrollments. */
public interface EnrollmentRepository extends JpaRepository<EnrollmentEntity, UUID> {

  Optional<EnrollmentEntity> findByClassIdAndMemberId(UUID classId, UUID memberId);

  Optional<EnrollmentEntity> findByBookingId(UUID bookingId);

  List<EnrollmentEntity> findByClassIdOrderByCreatedAt(UUID classId);

  List<EnrollmentEntity> findByMemberIdOrderByCreatedAtDesc(UUID memberId);

  long countByClassIdAndStatusIn(UUID classId, Collection<String> statuses);
}
