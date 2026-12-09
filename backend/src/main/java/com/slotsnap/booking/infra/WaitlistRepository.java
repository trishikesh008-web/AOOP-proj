package com.slotsnap.booking.infra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Persistence for waitlist entries. */
public interface WaitlistRepository extends JpaRepository<WaitlistEntryEntity, UUID> {

  Optional<WaitlistEntryEntity> findByClassIdAndMemberId(UUID classId, UUID memberId);

  List<WaitlistEntryEntity> findByClassIdAndStatusOrderByPositionAsc(UUID classId, String status);

  List<WaitlistEntryEntity> findByMemberIdOrderByCreatedAtDesc(UUID memberId);

  long countByClassIdAndStatus(UUID classId, String status);

  @Query(
      "select coalesce(max(w.position), 0) from WaitlistEntryEntity w "
          + "where w.classId = :classId and w.status = 'WAITING'")
  int maxWaitingPosition(UUID classId);

  @Query(
      "select coalesce(max(w.originalPosition), 0) from WaitlistEntryEntity w where w.classId = :classId")
  int maxOriginalPosition(UUID classId);
}
