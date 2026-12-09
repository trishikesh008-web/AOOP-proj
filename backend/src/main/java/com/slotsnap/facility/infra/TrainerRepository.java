package com.slotsnap.facility.infra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for trainers. */
public interface TrainerRepository extends JpaRepository<TrainerEntity, UUID> {

  Optional<TrainerEntity> findByUserId(UUID userId);

  List<TrainerEntity> findByActiveTrueOrderByDisplayName();
}
