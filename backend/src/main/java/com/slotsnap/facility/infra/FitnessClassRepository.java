package com.slotsnap.facility.infra;

import com.slotsnap.facility.domain.ClassStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for scheduled classes. */
public interface FitnessClassRepository extends JpaRepository<FitnessClassEntity, UUID> {

  List<FitnessClassEntity> findByStartsAtBetweenAndStatusOrderByStartsAt(
      Instant from, Instant to, ClassStatus status);

  List<FitnessClassEntity> findByTrainerIdAndStartsAtBetweenOrderByStartsAt(
      UUID trainerId, Instant from, Instant to);

  List<FitnessClassEntity> findByStatusAndStartsAtBefore(ClassStatus status, Instant cutoff);
}
