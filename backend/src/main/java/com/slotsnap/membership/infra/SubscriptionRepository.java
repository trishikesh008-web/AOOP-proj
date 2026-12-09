package com.slotsnap.membership.infra;

import com.slotsnap.membership.domain.SubscriptionStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Persistence for subscriptions. */
public interface SubscriptionRepository extends JpaRepository<SubscriptionEntity, UUID> {

  @Query("select s from SubscriptionEntity s where s.memberId = :memberId and s.status = 'ACTIVE'")
  Optional<SubscriptionEntity> findActive(UUID memberId);

  List<SubscriptionEntity> findByStatus(SubscriptionStatus status);

  List<SubscriptionEntity> findByStatusAndExpiresAtBefore(
      SubscriptionStatus status, Instant cutoff);

  List<SubscriptionEntity> findByStatusAndExpiresAtBetween(
      SubscriptionStatus status, Instant from, Instant to);

  List<SubscriptionEntity> findByMemberIdOrderByStartedAtDesc(UUID memberId);
}
