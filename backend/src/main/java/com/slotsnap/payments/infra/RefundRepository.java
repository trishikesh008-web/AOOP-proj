package com.slotsnap.payments.infra;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for refunds. */
public interface RefundRepository extends JpaRepository<RefundEntity, UUID> {

  List<RefundEntity> findByBookingId(UUID bookingId);

  boolean existsByBookingIdAndStatus(UUID bookingId, String status);
}
