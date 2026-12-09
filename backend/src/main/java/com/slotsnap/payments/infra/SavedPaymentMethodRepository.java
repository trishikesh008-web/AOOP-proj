package com.slotsnap.payments.infra;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for saved payment methods. */
public interface SavedPaymentMethodRepository
    extends JpaRepository<SavedPaymentMethodEntity, UUID> {

  Optional<SavedPaymentMethodEntity> findByMemberId(UUID memberId);
}
