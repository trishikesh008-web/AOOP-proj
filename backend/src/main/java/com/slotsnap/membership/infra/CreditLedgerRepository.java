package com.slotsnap.membership.infra;

import com.slotsnap.membership.domain.CreditReason;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for credit ledger entries. */
public interface CreditLedgerRepository extends JpaRepository<CreditLedgerEntity, UUID> {

  List<CreditLedgerEntity> findByMemberIdOrderByCreatedAtDesc(UUID memberId, Pageable pageable);

  Optional<CreditLedgerEntity> findFirstByMemberIdOrderByCreatedAtDesc(UUID memberId);

  boolean existsByMemberIdAndReasonAndPeriod(UUID memberId, CreditReason reason, String period);

  boolean existsByBookingIdAndReason(UUID bookingId, CreditReason reason);
}
