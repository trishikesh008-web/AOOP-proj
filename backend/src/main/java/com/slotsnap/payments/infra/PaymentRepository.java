package com.slotsnap.payments.infra;

import com.slotsnap.payments.domain.PaymentStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for payments. */
public interface PaymentRepository extends JpaRepository<PaymentEntity, UUID> {

  Optional<PaymentEntity> findByGatewayAndOrderId(String gateway, String orderId);

  Optional<PaymentEntity> findByMemberIdAndIdempotencyKey(UUID memberId, String idempotencyKey);

  List<PaymentEntity> findByBookingIdOrderByCreatedAtDesc(UUID bookingId);

  Optional<PaymentEntity> findFirstByBookingIdAndStatusOrderByCreatedAtDesc(
      UUID bookingId, PaymentStatus status);

  List<PaymentEntity> findByStatus(PaymentStatus status);
}
