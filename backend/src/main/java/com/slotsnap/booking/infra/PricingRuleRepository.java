package com.slotsnap.booking.infra;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence for pricing rules. */
public interface PricingRuleRepository extends JpaRepository<PricingRuleEntity, UUID> {

  List<PricingRuleEntity> findByActiveTrueOrderByPriorityDesc();
}
