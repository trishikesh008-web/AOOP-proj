package com.slotsnap.membership.infra;

import com.slotsnap.shared.domain.TierCode;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for tier benefits. */
public interface TierBenefitRepository extends JpaRepository<TierBenefitEntity, TierCode> {}
