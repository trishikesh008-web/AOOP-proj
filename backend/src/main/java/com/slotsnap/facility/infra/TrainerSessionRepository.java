package com.slotsnap.facility.infra;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for personal training sessions. */
public interface TrainerSessionRepository extends JpaRepository<TrainerSessionEntity, UUID> {

  List<TrainerSessionEntity> findByTrainerIdAndStartsAtAfterOrderByStartsAt(
      UUID trainerId, Instant from);

  List<TrainerSessionEntity> findByMemberIdOrderByStartsAtDesc(UUID memberId);
}
