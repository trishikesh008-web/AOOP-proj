package com.slotsnap.facility.infra;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Persistence for maintenance blocks. */
public interface MaintenanceBlockRepository extends JpaRepository<MaintenanceBlockEntity, UUID> {

  @Query(
      "select m from MaintenanceBlockEntity m where m.courtId = :courtId "
          + "and m.startsAt < :to and m.endsAt > :from order by m.startsAt")
  List<MaintenanceBlockEntity> findOverlapping(UUID courtId, Instant from, Instant to);
}
