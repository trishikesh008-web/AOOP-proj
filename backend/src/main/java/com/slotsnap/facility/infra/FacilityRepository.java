package com.slotsnap.facility.infra;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for facilities. */
public interface FacilityRepository extends JpaRepository<FacilityEntity, UUID> {

  List<FacilityEntity> findByActiveTrueOrderByName();
}
