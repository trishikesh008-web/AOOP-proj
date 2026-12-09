package com.slotsnap.facility.infra;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for trainer availability windows. */
public interface TrainerAvailabilityRepository
    extends JpaRepository<TrainerAvailabilityEntity, UUID> {

  List<TrainerAvailabilityEntity> findByTrainerIdAndStartsAtAfterOrderByStartsAt(
      UUID trainerId, Instant from);
}
