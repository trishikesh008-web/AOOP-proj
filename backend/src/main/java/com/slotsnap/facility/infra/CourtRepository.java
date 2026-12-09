package com.slotsnap.facility.infra;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for courts. */
public interface CourtRepository extends JpaRepository<CourtEntity, UUID> {

  List<CourtEntity> findByFacilityIdOrderByName(UUID facilityId);

  List<CourtEntity> findByActiveTrue();
}
